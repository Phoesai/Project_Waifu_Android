package com.phoesai.waifuagent.ui.navigation

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.phoesai.waifuagent.assist.LaunchAction
import com.phoesai.waifuagent.data.db.ActionProposalEntity
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.proposals.ProposalExecutor
import com.phoesai.waifuagent.data.proposals.ProposalStatus
import com.phoesai.waifuagent.data.proposals.RequestResult
import com.phoesai.waifuagent.data.proposals.WaifuTool
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.reminders.ReminderTimes
import com.phoesai.waifuagent.data.safety.SafetyPolicyRepository
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.data.settings.AppSettingsRepository
import com.phoesai.waifuagent.data.sync.TursoSyncRepository
import com.phoesai.waifuagent.data.tools.ToolRunner
import com.phoesai.waifuagent.data.voice.SttManager
import com.phoesai.waifuagent.data.voice.TtsManager
import com.phoesai.waifuagent.service.FloatingOrbService
import com.phoesai.waifuagent.ui.components.ApprovalOverlay
import com.phoesai.waifuagent.ui.screens.AssistantScreen
import com.phoesai.waifuagent.ui.screens.BrainScreen
import com.phoesai.waifuagent.ui.screens.ChatController
import com.phoesai.waifuagent.ui.screens.ChatScreen
import com.phoesai.waifuagent.ui.screens.ControlScreen
import com.phoesai.waifuagent.ui.screens.ToolRequester
import com.phoesai.waifuagent.ui.screens.ToolsScreen
import com.phoesai.waifuagent.ui.theme.ProjectWaifuTheme
import com.phoesai.waifuagent.ui.theme.WaifuBackdrop
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** App shell: persona theme, header, the selected tab, and the bottom bar. */
@Composable
fun WaifuApp(
    settingsRepository: AppSettingsRepository,
    secretStore: SecretStore,
    repository: WaifuRepository,
    tursoSync: TursoSyncRepository,
    sttManager: SttManager,
    ttsManager: TtsManager,
    reminderScheduler: ReminderScheduler,
    safetyPolicy: SafetyPolicyRepository,
    isAppInFront: () -> Boolean,
    launchAction: StateFlow<LaunchAction?>,
    onTakeLaunchAction: (LaunchAction) -> Boolean,
) {
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val secretStatuses by secretStore.statuses.collectAsStateWithLifecycle()
    val pendingSyncCount by repository.observePendingSyncCount().collectAsStateWithLifecycle(initialValue = 0)
    var tab by rememberSaveable { mutableStateOf(AppTab.CHAT) }
    val tabStates = rememberSaveableStateHolder()
    val persona = WaifuPersona.fromId(settings.activePersonaId)
    val appScope = rememberCoroutineScope()
    val updateSettings: ((AppSettings) -> AppSettings) -> Unit = { transform ->
        settingsRepository.update(transform)
        val updated = settingsRepository.settings.value
        appScope.launch { repository.syncMasterProfile(updated) }
    }
    val appContext = LocalContext.current.applicationContext
    val selectPersona = { next: WaifuPersona ->
        updateSettings { it.copy(activePersonaId = next.id) }
        FloatingOrbService.refreshPersona(appContext)
    }

    val chatController = remember(appContext, secretStore, repository) {
        ChatController(
            appContext = appContext,
            secretStore = secretStore,
            repository = repository,
            scope = appScope,
            stt = sttManager,
            tts = ttsManager,
            reminderScheduler = reminderScheduler,
            currentSettings = { settingsRepository.settings.value },
        )
    }

    // The approval gate. Every tool goes through the executor, and this shell shows the approval overlay.
    val policy by safetyPolicy.policy.collectAsStateWithLifecycle()
    val pendingProposals by remember(repository) { repository.observePendingProposals() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var activeApprovalId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeApproval = pendingProposals.firstOrNull { it.id == activeApprovalId }
    val executor = remember(appContext, repository, safetyPolicy, chatController) {
        val currentPolicy = { safetyPolicy.policy.value }
        val runner = ToolRunner(
            context = appContext,
            repository = repository,
            policy = currentPolicy,
            isAppInFront = isAppInFront,
            beforeChatClear = chatController::prepareForClear,
            afterDataDeleted = chatController::reloadMessages,
        )
        ProposalExecutor(repository, currentPolicy, runner::run)
    }
    val showResult: (RequestResult) -> Unit = { result ->
        val message = when (result) {
            is RequestResult.NeedsApproval -> {
                activeApprovalId = result.proposalId
                null
            }
            is RequestResult.NotHandled -> result.message
            is RequestResult.Finished -> result.proposal.resultMessage.takeIf { result.proposal.needsNotice() }
        }
        if (message != null) Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
    }
    val requester = ToolRequester { tool, title, description, payload ->
        appScope.launch { showResult(executor.request(tool, persona.id, title, description, payload)) }
    }
    val cancelProposal: (String) -> Unit = { id -> appScope.launch { showResult(executor.cancel(id)) } }

    // Alarms do not survive a force stop, and reminders pulled by cloud sync have none yet.
    // Scheduling an existing reminder again only replaces its alarm.
    val rescheduleReminders: () -> Unit = {
        appScope.launch(Dispatchers.IO) {
            val active = repository.getActiveFutureReminders(ReminderTimes.toUtcIso(Instant.now()))
            if (active is DbResult.Success) active.value.forEach(reminderScheduler::schedule)
        }
    }
    val onSyncCompleted: () -> Unit = {
        chatController.reloadMessages()
        rescheduleReminders()
    }
    var lastExactAllowed by remember { mutableStateOf<Boolean?>(null) }

    LifecycleStartEffect(chatController) {
        chatController.isAppVisible = true
        onStopOrDispose {
            chatController.isAppVisible = false
            sttManager.cancel() // the microphone is only ever used while the app is on screen
        }
    }
    LifecycleResumeEffect(chatController) {
        ttsManager.refreshAvailability()
        appScope.launch { repository.expireStaleProposals() }
        // First start, or the user just changed the exact alarm setting.
        val exactAllowed = reminderScheduler.canScheduleExact()
        if (exactAllowed != lastExactAllowed) {
            lastExactAllowed = exactAllowed
            rescheduleReminders()
        }
        onPauseOrDispose { }
    }

    // From the assistant gesture, the orb or a notification. Taken once, and only while on screen.
    val pendingLaunch by launchAction.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(pendingLaunch) {
        val action = pendingLaunch ?: return@LaunchedEffect
        lifecycle.withResumed {
            if (onTakeLaunchAction(action)) {
                tab = action.tab
                if (action.isVoiceStillWanted()) chatController.triggerVoiceFromAssist()
            }
        }
    }

    LaunchedEffect(secretStore) { secretStore.refresh() }
    BackHandler(enabled = tab != AppTab.CHAT) { tab = AppTab.CHAT }

    ProjectWaifuTheme(persona) {
        WaifuBackdrop {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                topBar = { WaifuHeader(tab, persona, secretStatuses, onPersonaSelected = selectPersona) },
                bottomBar = { WaifuBottomBar(tab, onSelect = { tab = it }) },
            ) { barPadding ->
                // The bars already cover the system bars, so what is left for safeDrawingPadding()
                // is the keyboard: focused fields stay visible above it.
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(barPadding)
                        .consumeWindowInsets(barPadding)
                        .safeDrawingPadding(),
                ) {
                    tabStates.SaveableStateProvider(tab.name) {
                        when (tab) {
                            AppTab.CHAT -> ChatScreen(
                                persona = persona,
                                settings = settings,
                                secretStatuses = secretStatuses,
                                controller = chatController,
                                onPersonaSelected = selectPersona,
                                onVoiceLanguageChange = { next -> updateSettings { it.copy(voiceLanguage = next) } },
                                onOpenControl = { tab = AppTab.CONTROL },
                                onOpenBrain = { tab = AppTab.BRAIN },
                                pendingProposalCount = pendingProposals.size,
                                onOpenProposals = {
                                    val only = pendingProposals.singleOrNull()
                                    if (only != null) activeApprovalId = only.id else tab = AppTab.TOOLS
                                },
                                onClearChat = {
                                    requester.request(
                                        tool = WaifuTool.CLEAR_CHAT,
                                        title = "Clear the whole chat",
                                        description = "Deletes all messages of all personas and their copied images. " +
                                            "This cannot be undone.",
                                        payload = "{}",
                                    )
                                },
                            )
                            AppTab.ASSISTANT -> AssistantScreen(
                                repository = repository,
                                reminderScheduler = reminderScheduler,
                                settings = settings,
                                persona = persona,
                            )
                            AppTab.BRAIN -> BrainScreen(
                                repository = repository,
                                tursoSync = tursoSync,
                                activePersona = persona,
                                onSyncCompleted = onSyncCompleted,
                            )
                            AppTab.TOOLS -> {
                                val proposals by remember(repository) { repository.observeActionProposals() }
                                    .collectAsStateWithLifecycle(initialValue = null)
                                ToolsScreen(
                                    policy = policy,
                                    proposals = proposals,
                                    timezone = settings.timezone,
                                    requester = requester,
                                    isChatBusy = chatController.isSending || chatController.pendingDelegation != null,
                                    onSendToChat = {
                                        chatController.attachScreen(it)
                                        tab = AppTab.CHAT
                                    },
                                    onSummarizePage = { page ->
                                        if (chatController.summarizeWebPage(page, persona, settings)) {
                                            tab = AppTab.CHAT
                                        } else {
                                            Toast.makeText(
                                                appContext,
                                                "Finish the current Chat request first.",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                    onReviewProposal = { activeApprovalId = it.id },
                                    onRejectProposal = { cancelProposal(it.id) },
                                )
                            }
                            AppTab.CONTROL -> ControlScreen(
                                settings = settings,
                                persona = persona,
                                secretStore = secretStore,
                                secretStatuses = secretStatuses,
                                tursoSync = tursoSync,
                                sttManager = sttManager,
                                ttsManager = ttsManager,
                                pendingSyncCount = pendingSyncCount,
                                safetyPolicy = safetyPolicy,
                                requester = requester,
                                onPersonaSelected = selectPersona,
                                onSettingsChange = updateSettings,
                                onSyncCompleted = onSyncCompleted,
                            )
                        }
                    }
                }
            }
        }
        activeApproval?.let { proposal ->
            ApprovalOverlay(
                proposal = proposal,
                onApprove = { confirmedStepTwo ->
                    activeApprovalId = null
                    appScope.launch { showResult(executor.approve(proposal.id, confirmedStepTwo)) }
                },
                onCancel = {
                    activeApprovalId = null
                    cancelProposal(proposal.id)
                },
                onClose = { activeApprovalId = null },
                onExpired = { appScope.launch { repository.expireStaleProposals() } },
            )
        }
    }
}

/** Opening an app or a draft shows itself; everything else that ran, and every failure, needs a message. */
private fun ActionProposalEntity.needsNotice(): Boolean = when (status) {
    ProposalStatus.FAILED.name -> true
    ProposalStatus.SUCCESS.name -> WaifuTool.fromId(toolId) !in
        setOf(WaifuTool.OPEN_APP, WaifuTool.DRAFT_CALL, WaifuTool.DRAFT_SMS)
    else -> false
}
