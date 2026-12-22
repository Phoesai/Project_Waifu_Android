package com.phoesai.waifuagent.ui.navigation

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettingsRepository
import com.phoesai.waifuagent.ui.screens.AssistantScreen
import com.phoesai.waifuagent.ui.screens.BrainScreen
import com.phoesai.waifuagent.ui.screens.ChatController
import com.phoesai.waifuagent.ui.screens.ChatScreen
import com.phoesai.waifuagent.ui.screens.ControlScreen
import com.phoesai.waifuagent.ui.screens.ToolsScreen
import com.phoesai.waifuagent.ui.theme.ProjectWaifuTheme
import com.phoesai.waifuagent.ui.theme.WaifuBackdrop
import com.phoesai.waifuagent.ui.theme.WaifuPersona

/** App shell: persona theme, header, the selected tab, and the bottom bar. */
@Composable
fun WaifuApp(settingsRepository: AppSettingsRepository, secretStore: SecretStore) {
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val secretStatuses by secretStore.statuses.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(AppTab.CHAT) }
    val tabStates = rememberSaveableStateHolder()
    val persona = WaifuPersona.fromId(settings.activePersonaId)
    val selectPersona = { next: WaifuPersona -> settingsRepository.update { it.copy(activePersonaId = next.id) } }

    val appContext = LocalContext.current.applicationContext
    val chatScope = rememberCoroutineScope()
    val chatController = remember(appContext, secretStore) {
        ChatController(appContext, secretStore, chatScope)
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
                                onOpenControl = { tab = AppTab.CONTROL },
                            )
                            AppTab.ASSISTANT -> AssistantScreen()
                            AppTab.BRAIN -> BrainScreen()
                            AppTab.TOOLS -> ToolsScreen()
                            AppTab.CONTROL -> ControlScreen(
                                settings = settings,
                                persona = persona,
                                secretStore = secretStore,
                                secretStatuses = secretStatuses,
                                onPersonaSelected = selectPersona,
                                onSettingsChange = settingsRepository::update,
                            )
                        }
                    }
                }
            }
        }
    }
}
