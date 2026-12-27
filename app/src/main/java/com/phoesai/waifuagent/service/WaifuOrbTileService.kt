package com.phoesai.waifuagent.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.phoesai.waifuagent.R
import com.phoesai.waifuagent.assist.WaifuIntents
import com.phoesai.waifuagent.ui.navigation.AppTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings tile to toggle the Floating HUD Orb on/off directly from the HyperOS / Android
 * notification shade. Ported from `My_AI_Waifu`'s `CapsuleTileService`.
 *
 * Never fakes state: reflects [OrbState.state] (`isRunning`) and real overlay permission
 * (`Settings.canDrawOverlays`). If overlay permission is missing, tapping opens the TOOLS tab
 * so the user can grant it manually.
 */
class WaifuOrbTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch {
            OrbState.state.collect { runtime ->
                refresh(isRunning = runtime.isRunning)
            }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        listening = null
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::toggle) else toggle()
    }

    private fun toggle() {
        val isRunning = OrbState.state.value.isRunning
        if (isRunning) {
            FloatingOrbService.stop(this)
            refresh(isRunning = false)
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Grant \"Display over other apps\" in TOOLS first.",
                Toast.LENGTH_LONG,
            ).show()
            openToolsTab()
            refresh(isRunning = false)
            return
        }

        val error = FloatingOrbService.start(this)
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            openToolsTab()
        }
        refresh(isRunning = OrbState.state.value.isRunning)
    }

    private fun openToolsTab() {
        val intent = WaifuIntents.buildMainIntent(this, AppTab.TOOLS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                REQUEST_OPEN_TOOLS,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    private fun refresh(isRunning: Boolean) {
        val tile = qsTile ?: return
        val hasOverlay = Settings.canDrawOverlays(this)
        tile.label = getString(R.string.qs_tile_orb_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_reminder)
        tile.state = if (isRunning && hasOverlay) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                isRunning && hasOverlay -> "On"
                !hasOverlay -> "Overlay needed"
                else -> "Off"
            }
        }
        tile.updateTile()
    }

    companion object {
        private const val REQUEST_OPEN_TOOLS = 7410

        fun requestListeningState(context: Context) {
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, WaifuOrbTileService::class.java),
                )
            }
        }
    }
}
