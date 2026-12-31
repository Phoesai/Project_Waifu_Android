package com.phoesai.waifuagent.ui.navigation

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.phoesai.waifuagent.data.proposals.effectiveRisk
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.reminders.ReminderTimes
import com.phoesai.waifuagent.data.reminders.describe
import com.phoesai.waifuagent.ui.screens.ScheduledTaskMode
import com.phoesai.waifuagent.data.safety.SafetyPolicyRepository
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretResult
import com.phoesai.waifuagent.data.security.SecretStatus
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.data.settings.AppSettingsRepository
import com.phoesai.waifuagent.data.sync.SyncPhase
import com.phoesai.waifuagent.data.sync.TursoSyncRepository
import com.phoesai.waifuagent.data.tools.ToolRunner
import com.phoesai.waifuagent.data.voice.SttManager
import com.phoesai.waifuagent.data.voice.SttState
import com.phoesai.waifuagent.data.voice.TtsAvailability
import com.phoesai.waifuagent.data.voice.TtsManager
import com.phoesai.waifuagent.data.voice.TtsState
import com.phoesai.waifuagent.service.FloatingOrbService
import com.phoesai.waifuagent.service.HologramState
import com.phoesai.waifuagent.service.OrbState
import com.phoesai.waifuagent.ui.deriveAiDiagnostics
import com.phoesai.waifuagent.ui.components.AICoreHeroCard
import com.phoesai.waifuagent.ui.components.AICoreState
import com.phoesai.waifuagent.ui.components.ApprovalOverlay
import com.phoesai.waifuagent.ui.components.NewProjectDialog
import com.phoesai.waifuagent.ui.components.TelemetrySnapshot
import com.phoesai.waifuagent.ui.components.TelemetryStrip
import com.phoesai.waifuagent.ui.components.TelegramPairingDialog
import com.phoesai.waifuagent.ui.components.VoiceMatrixBar
import com.phoesai.waifuagent.ui.components.VoiceMatrixState
import com.phoesai.waifuagent.ui.components.WaifuSideDrawer
import com.phoesai.waifuagent.ui.screens.AboutScreen
import com.phoesai.waifuagent.ui.screens.AdvancedSettingsScreen
import com.phoesai.waifuagent.ui.screens.AiCallsAnswerScreen
import com.phoesai.waifuagent.ui.screens.AiCallsDialScreen
import com.phoesai.waifuagent.ui.screens.AiCallsTab
import com.phoesai.waifuagent.ui.screens.AssistantScreen
import com.phoesai.waifuagent.ui.screens.BackupDataScreen
import com.phoesai.waifuagent.ui.screens.BrainGraphScreen
import com.phoesai.waifuagent.ui.screens.BrainScreen
import com.phoesai.waifuagent.ui.screens.BrowserStartScreen
import com.phoesai.waifuagent.ui.screens.ChannelUiStatus
import com.phoesai.waifuagent.ui.screens.ChatController
import com.phoesai.waifuagent.ui.screens.ChatScreen
import com.phoesai.waifuagent.ui.screens.ControlScreen
import com.phoesai.waifuagent.ui.screens.FilesManagerScreen
import com.phoesai.waifuagent.ui.screens.ManagedFileItem
import com.phoesai.waifuagent.ui.screens.MessagingChannelsScreen
import com.phoesai.waifuagent.ui.screens.PhoneSettingsScreen
import com.phoesai.waifuagent.ui.screens.ScheduledTaskComposerScreen
import com.phoesai.waifuagent.ui.screens.SettingsTreeScreen
import com.phoesai.waifuagent.ui.screens.TeachMeOnceScreen
import com.phoesai.waifuagent.ui.screens.ToolRequester
import com.phoesai.waifuagent.ui.screens.ToolsScreen
import com.phoesai.waifuagent.ui.screens.defaultMessagingChannels
import com.phoesai.waifuagent.ui.screens.loadLocalManagedFiles
import com.phoesai.waifuagent.ui.screens.mapBrainGraphNodes
import com.phoesai.waifuagent.ui.theme.ProjectWaifuTheme
import com.phoesai.waifuagent.ui.theme.WaifuBackdrop
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** App shell: persona theme, side drawer, header, selected tab, overlays, and bottom bar. */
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
    var tab by rememberSaveable { mutableStateOf(AppTab.CHAT) }
    var activeOverlay by rememberSaveable { mutableStateOf<OverlayRoute?>(null) }
    var showNewProjectDialog by rememberSaveable { mutableStateOf(false) }
    var showTelegramPairingDialog by rememberSaveable { mutableStateOf(false) }
    var telegramPairingError by rememberSaveable { mutableStateOf<String?>(null) }
    var drawerSearchQuery by rememberSaveable { mutableStateOf("") }
    var browserQuery by rememberSaveable { mutableStateOf("") }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val tabStates = rememberSaveableStateHolder()
    val persona = WaifuPersona.fromId(settings.activePersonaId)
    val appScope = rememberCoroutineScope()
    val syncUiStateFlow = remember(tursoSync, repository, appScope) {
        tursoSync.observeUiState(repository.observePendingSyncCount(), appScope)
    }
    val syncUiState by syncUiStateFlow.collectAsStateWithLifecycle()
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

    val liveSttState by chatController.sttState.collectAsStateWithLifecycle()
    val liveTtsState by ttsManager.state.collectAsStateWithLifecycle()
    val liveTtsAvailability by ttsManager.availability.collectAsStateWithLifecycle()
    val syncStateLabel = when {
        syncUiState.phase == SyncPhase.SYNCING -> "SYNCING"
        syncUiState.pendingChanges > 0 || syncUiState.phase == SyncPhase.PENDING -> "PENDING"
        syncUiState.phase == SyncPhase.OK -> "SYNCED"
        else -> "OFFLINE"
    }
    val activeVoiceAvailability = liveTtsAvailability[settings.voiceLanguage]
    val voiceMatrixState = when {
        activeVoiceAvailability is TtsAvailability.Unavailable -> VoiceMatrixState.NO_ENGINE
        activeVoiceAvailability is TtsAvailability.MissingVoiceData -> VoiceMatrixState.MISSING_VOICE
        !settings.autoSpeak -> VoiceMatrixState.MUTED
        else -> VoiceMatrixState.READY
    }
    val voiceStatusLabel = when (voiceMatrixState) {
        VoiceMatrixState.MISSING_VOICE -> "NO ${settings.voiceLanguage.tag} VOICE"
        else -> voiceMatrixState.pillLabel
    }
    var batteryInfo by remember { mutableStateOf(readBatteryInfo(appContext)) }
    var heapInfo by remember { mutableStateOf(readHeapInfo()) }
    LaunchedEffect(appContext) {
        while (true) {
            batteryInfo = readBatteryInfo(appContext)
            heapInfo = readHeapInfo()
            kotlinx.coroutines.delay(15_000L)
        }
    }
    val savedAiKeyCount = SecretId.AI_KEYS.count { secretStatuses[it] is SecretStatus.Saved }
    val telemetrySnapshot = TelemetrySnapshot(
        savedAiKeys = savedAiKeyCount,
        totalAiKeys = SecretId.AI_KEYS.size,
        heapUsedMb = heapInfo.first,
        heapMaxMb = heapInfo.second,
        syncLabel = when (syncStateLabel) {
            "SYNCED" -> "OK"
            "SYNCING" -> "SYNC"
            "PENDING" -> "PEND"
            else -> "OFF"
        },
        syncCaption = syncStateLabel,
        syncProgress = when (syncStateLabel) {
            "SYNCED" -> 1f
            "SYNCING" -> 0.65f
            "PENDING" -> 0.35f
            else -> 0f
        },
        voiceLabel = when {
            voiceMatrixState == VoiceMatrixState.READY && savedAiKeyCount > 0 -> "RDY"
            savedAiKeyCount == 0 -> "KEY"
            else -> "OFF"
        },
        voiceCaption = when {
            voiceMatrixState == VoiceMatrixState.READY && savedAiKeyCount > 0 -> "READY"
            savedAiKeyCount == 0 -> "NO KEY"
            else -> "OFF"
        },
        voiceProgress = when {
            voiceMatrixState == VoiceMatrixState.READY && savedAiKeyCount > 0 -> 1f
            voiceMatrixState == VoiceMatrixState.READY -> 0.5f
            else -> 0f
        },
    )
    val orbHologramState = when {
        liveSttState is SttState.Listening -> HologramState.LISTENING
        liveSttState is SttState.Transcribing -> HologramState.THINKING
        liveTtsState is TtsState.Speaking -> HologramState.SPEAKING
        chatController.hudState == AICoreState.THINKING || chatController.hudState == AICoreState.EXECUTING ->
            HologramState.THINKING
        chatController.hudState == AICoreState.SPEAKING -> HologramState.SPEAKING
        else -> HologramState.STANDBY
    }
    LaunchedEffect(orbHologramState) {
        OrbState.setHologramState(orbHologramState)
    }
    DisposableEffect(Unit) {
        onDispose { OrbState.setHologramState(HologramState.STANDBY) }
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
            chatController.cancelListening() // the microphone is only ever used while the app is on screen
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
                activeOverlay = null
                tab = action.tab
                if (action.isVoiceStillWanted()) chatController.triggerVoiceFromAssist()
            }
        }
    }

    LaunchedEffect(secretStore) { secretStore.refresh() }

    val closeDrawer: () -> Unit = { appScope.launch { drawerState.close() } }
    val openOverlay: (OverlayRoute) -> Unit = { route ->
        closeDrawer()
        activeOverlay = route
    }

    BackHandler(enabled = activeOverlay != null || drawerState.isOpen || tab != AppTab.CHAT) {
        when {
            activeOverlay != null -> activeOverlay = null
            drawerState.isOpen -> closeDrawer()
            tab != AppTab.CHAT -> tab = AppTab.CHAT
        }
    }

    ProjectWaifuTheme(persona) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = activeOverlay == null,
            drawerContent = {
                WaifuSideDrawer(
                    persona = persona,
                    searchQuery = drawerSearchQuery,
                    onSearchQueryChange = { drawerSearchQuery = it },
                    settingsHasAlert = pendingProposals.isNotEmpty(),
                    onNewChatClick = {
                        closeDrawer()
                        activeOverlay = null
                        tab = AppTab.CHAT
                    },
                    onItemClick = { item ->
                        when (item.id) {
                            "channels" -> openOverlay(OverlayRoute.MESSAGING_CHANNELS)
                            "browser" -> openOverlay(OverlayRoute.BROWSER)
                            "saved_tasks" -> {
                                closeDrawer()
                                activeOverlay = null
                                tab = AppTab.TOOLS
                            }
                            "scheduled_tasks" -> openOverlay(OverlayRoute.SCHEDULED_TASK_COMPOSER)
                            "files" -> openOverlay(OverlayRoute.FILES_MANAGER)
                            "assistant" -> {
                                closeDrawer()
                                activeOverlay = null
                                tab = AppTab.ASSISTANT
                            }
                            "new_project" -> {
                                closeDrawer()
                                showNewProjectDialog = true
                            }
                            else -> closeDrawer()
                        }
                    },
                    onSettingsClick = { openOverlay(OverlayRoute.SETTINGS_TREE) },
                )
            },
        ) {
            WaifuBackdrop {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                    topBar = {
                        WaifuHeader(
                            tab = tab,
                            persona = persona,
                            secretStatuses = secretStatuses,
                            onPersonaSelected = selectPersona,
                            onMenuClick = { appScope.launch { drawerState.open() } },
                            onVaultClick = {
                                activeOverlay = null
                                tab = AppTab.CONTROL
                            },
                            syncStateLabel = syncStateLabel,
                            batteryPercent = batteryInfo.first,
                            isCharging = batteryInfo.second,
                            voiceStatusLabel = voiceStatusLabel,
                        )
                    },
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
                                AppTab.CHAT -> {
                                    val showHeroDeck = chatController.messages.isEmpty() && !chatController.isSending
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        AnimatedVisibility(
                                            visible = showHeroDeck,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut(),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                AICoreHeroCard(
                                                    state = chatController.hudState,
                                                    persona = persona,
                                                    statusBadgeText = if (savedAiKeyCount > 0) "ONLINE" else "NO KEY",
                                                    onTapForVoice = { chatController.triggerVoiceFromAssist() },
                                                    orbSize = 112.dp,
                                                )
                                                VoiceMatrixBar(
                                                    state = voiceMatrixState,
                                                    labelOverride = voiceStatusLabel,
                                                )
                                                TelemetryStrip(
                                                    snapshot = telemetrySnapshot,
                                                    onMemoryContextClick = { tab = AppTab.BRAIN },
                                                )
                                            }
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                        ChatScreen(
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
                                        }
                                    }
                                }
                                    AppTab.ASSISTANT -> AssistantScreen(
                                    repository = repository,
                                    reminderScheduler = reminderScheduler,
                                    settings = settings,
                                    persona = persona,
                                )
                                AppTab.BRAIN -> BrainScreen(
                                    repository = repository,
                                    tursoSync = tursoSync,
                                    syncUiState = syncUiState,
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
                                        secretStore = secretStore,
                                        settings = settings,
                                        persona = persona,
                                        requester = requester,
                                        onSendToChat = {
                                            chatController.attachScreen(it)
                                            tab = AppTab.CHAT
                                        },
                                        onOpenControl = { tab = AppTab.CONTROL },
                                        onReviewProposal = { activeApprovalId = it.id },
                                        onApproveProposal = { proposal ->
                                            if (proposal.effectiveRisk.needsTwoSteps) {
                                                activeApprovalId = proposal.id
                                            } else {
                                                appScope.launch {
                                                    showResult(executor.approve(proposal.id, confirmedStepTwo = false))
                                                }
                                            }
                                        },
                                        onRejectProposal = { cancelProposal(it.id) },
                                    )
                                }
                                AppTab.CONTROL -> ControlScreen(
                                    settings = settings,
                                    persona = persona,
                                    secretStore = secretStore,
                                    secretStatuses = secretStatuses,
                                    tursoSync = tursoSync,
                                    syncUiState = syncUiState,
                                    sttManager = sttManager,
                                    ttsManager = ttsManager,
                                    safetyPolicy = safetyPolicy,
                                    requester = requester,
                                    onPersonaSelected = selectPersona,
                                    onSettingsChange = updateSettings,
                                    onSyncCompleted = onSyncCompleted,
                                    aiDiagnostics = deriveAiDiagnostics(
                                        messages = chatController.messages,
                                        missingAllKeys = chatController.lastErrorMissingKeys,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        activeOverlay?.let { route ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                when (route) {
                    OverlayRoute.SETTINGS_TREE -> SettingsTreeScreen(
                        persona = persona,
                        onBack = { activeOverlay = null },
                        onItemClick = { item ->
                            when (item.id) {
                                "messaging" -> activeOverlay = OverlayRoute.MESSAGING_CHANNELS
                                "calls" -> activeOverlay = OverlayRoute.AI_CALLS_ANSWER
                                "memory" -> activeOverlay = OverlayRoute.BRAIN_GRAPH
                                "backup" -> activeOverlay = OverlayRoute.BACKUP_DATA
                                "advanced" -> activeOverlay = OverlayRoute.ADVANCED
                                "about" -> activeOverlay = OverlayRoute.ABOUT
                                "models", "voice", "notifications", "appearance", "privacy" -> {
                                    activeOverlay = null
                                    tab = AppTab.CONTROL
                                }
                                else -> activeOverlay = null
                            }
                        },
                    )
                    OverlayRoute.MESSAGING_CHANNELS -> {
                        val tokenStatus = secretStatuses[SecretId.TELEGRAM_BOT_TOKEN]
                        val ownerStatus = secretStatuses[SecretId.TELEGRAM_OWNER_ID]
                        val telegramError = (tokenStatus as? SecretStatus.Error)?.message
                            ?: (ownerStatus as? SecretStatus.Error)?.message
                        val telegramStatus = when {
                            telegramError != null -> ChannelUiStatus.FAILED
                            tokenStatus == SecretStatus.Saved && ownerStatus == SecretStatus.Saved ->
                                ChannelUiStatus.CREDENTIALS_SAVED
                            else -> ChannelUiStatus.NOT_PAIRED
                        }
                        MessagingChannelsScreen(
                            persona = persona,
                            channels = defaultMessagingChannels(
                                telegramStatus = telegramStatus,
                                telegramError = telegramError,
                            ),
                            onBack = { activeOverlay = OverlayRoute.SETTINGS_TREE },
                            onChannelClick = { item ->
                                if (item.id == "telegram") {
                                    telegramPairingError = telegramError
                                    showTelegramPairingDialog = true
                                }
                            },
                        )
                    }
                    OverlayRoute.BROWSER -> BrowserStartScreen(
                        persona = persona,
                        query = browserQuery,
                        onQueryChange = { browserQuery = it },
                        onSubmitQuery = { query ->
                            Toast.makeText(appContext, "Opening: $query", Toast.LENGTH_SHORT).show()
                        },
                        onBack = { activeOverlay = null },
                    )
                    OverlayRoute.SCHEDULED_TASK_COMPOSER -> ScheduledTaskComposerScreen(
                        persona = persona,
                        onClose = { activeOverlay = null },
                        onSave = { draft ->
                            val now = Instant.now()
                            val zone = ReminderTimes.zoneOf(settings.timezone)
                            val dueAt = when {
                                draft.timeLabel.equals("In 15 min", ignoreCase = true) -> now.plusSeconds(15 * 60)
                                draft.timeLabel.equals("In 1 hr", ignoreCase = true) -> now.plusSeconds(60 * 60)
                                draft.timeLabel.equals("Tonight 9:00 PM", ignoreCase = true) -> {
                                    val today9 = now.atZone(zone).toLocalDate().atTime(21, 0).atZone(zone).toInstant()
                                    if (today9.isAfter(now)) today9 else today9.plusSeconds(86_400)
                                }
                                draft.timeLabel.equals("Tomorrow 9:00 AM", ignoreCase = true) ->
                                    ReminderTimes.tomorrowMorning(now, zone)
                                else -> now.plusSeconds(60 * 60)
                            }
                            val description = buildString {
                                append(draft.mode.label)
                                append(" · ")
                                append(draft.recurrence.label)
                                if (draft.condition.isNotBlank()) append(" · If: ${draft.condition}")
                                if (draft.timeWindow.isNotBlank()) append(" · Window: ${draft.timeWindow}")
                                if (draft.waitUntilIdle) append(" · Wait until idle")
                                if (draft.allowCall) append(" · Allow call")
                            }
                            appScope.launch {
                                when (
                                    val res = repository.createReminder(
                                        title = draft.prompt.trim(),
                                        description = description,
                                        reminderTimeUtcIso = ReminderTimes.toUtcIso(dueAt),
                                        agentId = persona.id,
                                    )
                                ) {
                                    is DbResult.Failure -> {
                                        Toast.makeText(appContext, res.message, Toast.LENGTH_LONG).show()
                                    }
                                    is DbResult.Success -> {
                                        val scheduleRes = reminderScheduler.schedule(res.value)
                                        val formatted = ReminderTimes.format(dueAt, zone)
                                        val modeTag = if (draft.mode == ScheduledTaskMode.RUN_TASK) "Task" else "Reminder"
                                        Toast.makeText(
                                            appContext,
                                            "$modeTag saved for $formatted. ${scheduleRes.describe()}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        activeOverlay = null
                                        tab = AppTab.ASSISTANT
                                    }
                                }
                            }
                        },
                    )
                    OverlayRoute.FILES_MANAGER -> {
                        var localFiles by remember { mutableStateOf<List<ManagedFileItem>>(emptyList()) }
                        LaunchedEffect(appContext) {
                            localFiles = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                loadLocalManagedFiles(appContext)
                            }
                        }
                        FilesManagerScreen(
                            persona = persona,
                            files = localFiles,
                            onBack = { activeOverlay = null },
                            onFileClick = { file ->
                                Toast.makeText(
                                    appContext,
                                    "${file.name} (${file.sizeLabel}) · ${file.sourceLabel}",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            onSelectionConfirmed = { ids ->
                                Toast.makeText(
                                    appContext,
                                    "${ids.size} file(s) selected",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                    }
                    OverlayRoute.AI_CALLS_ANSWER -> AiCallsAnswerScreen(
                        persona = persona,
                        onBack = { activeOverlay = OverlayRoute.SETTINGS_TREE },
                        onSettingsClick = { activeOverlay = OverlayRoute.PHONE_SETTINGS },
                        onTabSelected = { callsTab ->
                            if (callsTab == AiCallsTab.DIAL) activeOverlay = OverlayRoute.AI_CALLS_DIAL
                        },
                    )
                    OverlayRoute.AI_CALLS_DIAL -> AiCallsDialScreen(
                        persona = persona,
                        onBack = { activeOverlay = OverlayRoute.SETTINGS_TREE },
                        onSettingsClick = { activeOverlay = OverlayRoute.PHONE_SETTINGS },
                        onTabSelected = { tabName ->
                            if (tabName == "Answer") activeOverlay = OverlayRoute.AI_CALLS_ANSWER
                        },
                        onReviewCallTask = { draft ->
                            Toast.makeText(appContext, "Review gate ready for ${draft.phoneNumber}", Toast.LENGTH_SHORT).show()
                        },
                    )
                    OverlayRoute.PHONE_SETTINGS -> PhoneSettingsScreen(
                        persona = persona,
                        onBack = { activeOverlay = OverlayRoute.AI_CALLS_ANSWER },
                    )
                    OverlayRoute.TEACH_ME_ONCE -> TeachMeOnceScreen(
                        persona = persona,
                        onBack = { activeOverlay = null },
                        onStartDemonstration = { goal ->
                            Toast.makeText(appContext, "Ready to learn: $goal", Toast.LENGTH_SHORT).show()
                            activeOverlay = null
                        },
                    )
                    OverlayRoute.BRAIN_GRAPH -> {
                        val memories by remember(repository) {
                            repository.observeMemories(levelFilter = null, query = "")
                        }.collectAsStateWithLifecycle(initialValue = emptyList())
                        val knowledge by remember(repository) {
                            repository.observeKnowledge(query = "")
                        }.collectAsStateWithLifecycle(initialValue = emptyList())
                        val decisions by remember(repository) {
                            repository.observeDecisions(query = "")
                        }.collectAsStateWithLifecycle(initialValue = emptyList())
                        val tasks by remember(repository) {
                            repository.observeTasks(statusFilter = null)
                        }.collectAsStateWithLifecycle(initialValue = emptyList())
                        val graphNodes = remember(memories, knowledge, decisions, tasks) {
                            mapBrainGraphNodes(memories, knowledge, decisions, tasks)
                        }
                        BrainGraphScreen(
                            nodes = graphNodes,
                            persona = persona,
                            onBack = { activeOverlay = OverlayRoute.SETTINGS_TREE },
                            onAddNote = {
                                activeOverlay = null
                                tab = AppTab.BRAIN
                            },
                            onAddDecision = {
                                activeOverlay = null
                                tab = AppTab.BRAIN
                            },
                        )
                    }
                    OverlayRoute.BACKUP_DATA -> BackupDataScreen(
                        persona = persona,
                        onBack = { activeOverlay = OverlayRoute.SETTINGS_TREE },
                    )
                    OverlayRoute.ADVANCED -> AdvancedSettingsScreen(
                        persona = persona,
                        onBack = { activeOverlay = OverlayRoute.SETTINGS_TREE },
                    )
                    OverlayRoute.ABOUT -> AboutScreen(
                        persona = persona,
                        onBack = { activeOverlay = OverlayRoute.SETTINGS_TREE },
                    )
                }
            }
        }

        if (showNewProjectDialog) {
            NewProjectDialog(
                persona = persona,
                onDismiss = { showNewProjectDialog = false },
                onSave = { name ->
                    Toast.makeText(appContext, "Project created: $name", Toast.LENGTH_SHORT).show()
                    showNewProjectDialog = false
                },
            )
        }

        if (showTelegramPairingDialog) {
            val isTelegramPaired = secretStatuses[SecretId.TELEGRAM_BOT_TOKEN] == SecretStatus.Saved &&
                secretStatuses[SecretId.TELEGRAM_OWNER_ID] == SecretStatus.Saved
            TelegramPairingDialog(
                persona = persona,
                isPaired = isTelegramPaired,
                errorMessage = telegramPairingError,
                onDismiss = {
                    telegramPairingError = null
                    showTelegramPairingDialog = false
                },
                onSave = { botToken, ownerId ->
                    appScope.launch {
                        val tokenRes = secretStore.save(SecretId.TELEGRAM_BOT_TOKEN, botToken)
                        if (tokenRes is SecretResult.Failure) {
                            telegramPairingError = tokenRes.message
                            return@launch
                        }
                        val ownerRes = secretStore.save(SecretId.TELEGRAM_OWNER_ID, ownerId)
                        if (ownerRes is SecretResult.Failure) {
                            telegramPairingError = ownerRes.message
                            return@launch
                        }
                        telegramPairingError = null
                        showTelegramPairingDialog = false
                        Toast.makeText(appContext, "Telegram credentials saved securely.", Toast.LENGTH_SHORT).show()
                    }
                },
                onDisconnect = {
                    appScope.launch {
                        secretStore.clear(SecretId.TELEGRAM_BOT_TOKEN)
                        secretStore.clear(SecretId.TELEGRAM_OWNER_ID)
                        telegramPairingError = null
                        showTelegramPairingDialog = false
                        Toast.makeText(appContext, "Telegram disconnected.", Toast.LENGTH_SHORT).show()
                    }
                },
            )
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

/** Reads real Android battery level and charging state from [Intent.ACTION_BATTERY_CHANGED]. */
private fun readBatteryInfo(context: Context): Pair<Int, Boolean> {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    return percent.coerceIn(0, 100) to isCharging
}

/** Reads real JVM heap usage vs max heap in MB. */
private fun readHeapInfo(): Pair<Long, Long> {
    val rt = Runtime.getRuntime()
    val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
    val maxMb = rt.maxMemory() / (1024L * 1024L)
    return usedMb to maxMb
}
