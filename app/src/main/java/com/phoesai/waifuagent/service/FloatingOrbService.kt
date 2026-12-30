package com.phoesai.waifuagent.service

import android.animation.ValueAnimator
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.phoesai.waifuagent.R
import com.phoesai.waifuagent.assist.WaifuIntents
import com.phoesai.waifuagent.data.settings.AppSettingsRepository
import com.phoesai.waifuagent.ui.navigation.AppTab
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Shows the Floating HUD Orb over other apps. Only the user starts it (TOOLS tab); it is never started
 * on boot and not restarted after the system kills it. It never uses the microphone: "Mic" opens the
 * app, which listens while it is on screen.
 */
class FloatingOrbService : Service(), FloatingOrbView.Callbacks {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private lateinit var windowContext: Context
    private lateinit var windowManager: WindowManager
    private lateinit var prefs: SharedPreferences
    private lateinit var orbParams: WindowManager.LayoutParams

    private var orbView: FloatingOrbView? = null
    private var menuView: FloatingOrbMenu? = null
    private var snapAnimator: ValueAnimator? = null
    private var placement = OrbPlacement()
    private var dragStartX = 0
    private var dragStartY = 0

    /** If the user withdraws the permission, Android hides the orb but keeps the service alive. */
    private val overlayPermissionWatcher = AppOpsManager.OnOpChangedListener { _, _ ->
        mainHandler.post {
            if (orbView != null && !Settings.canDrawOverlays(this)) {
                fail("\"Display over other apps\" was turned off, so the orb was stopped.")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (orbView == null) showOrb()
            ACTION_REFRESH_PERSONA -> if (orbView == null) stopSelf() else refreshPersona()
            else -> stopSelf() // ACTION_STOP
        }
        return START_NOT_STICKY
    }

    private fun showOrb() {
        if (!Settings.canDrawOverlays(this)) return fail(OVERLAY_NEEDED_MESSAGE)
        try {
            enterForeground()
        } catch (e: RuntimeException) { // not allowed from the background, or a rejected service type
            Log.e(TAG, "startForeground failed", e)
            return fail("Android did not allow the orb service to start: ${e.message ?: e.javaClass.simpleName}")
        }
        try {
            addOrbWindow()
        } catch (e: RuntimeException) { // BadTokenException, SecurityException, ...
            Log.e(TAG, "Adding the orb window failed", e)
            return fail("Android did not allow the orb window: ${e.message ?: e.javaClass.simpleName}")
        }
        getSystemService(AppOpsManager::class.java)
            .startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, packageName, overlayPermissionWatcher)
        OrbState.onStarted()
        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            OrbState.state.collect { runtime ->
                orbView?.hologramState = runtime.hologramState
            }
        }
    }

    private fun fail(message: String) {
        OrbState.onError(message)
        stopSelf()
    }

    private fun enterForeground() {
        val channel = NotificationChannel(CHANNEL_ID, "Floating Orb", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shown while the Floating HUD Orb is on"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        val immutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0, WaifuIntents.buildMainIntent(this, AppTab.CHAT), immutable)
        val stop = PendingIntent.getService(this, 0, serviceIntent(this, ACTION_STOP), immutable)
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("Floating Orb is on")
            .setContentText("Tap the orb for Chat, Mic and Tasks. It does not listen in the background.")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Open", open)
            .addAction(0, "Stop", stop)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    // --- Windows ---

    private fun addOrbWindow() {
        // A window context follows the real screen, even while the app itself is in a small floating window.
        windowContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            createDisplayContext(display).createWindowContext(OVERLAY_TYPE, null)
        } else {
            this
        }
        windowManager = windowContext.getSystemService(WindowManager::class.java)
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaults = OrbPlacement()
        placement = OrbPlacement(
            isRightEdge = prefs.getBoolean(KEY_RIGHT_EDGE, defaults.isRightEdge),
            yFraction = prefs.getFloat(KEY_Y_FRACTION, defaults.yFraction),
        )
        orbParams = overlayParams(dp(ORB_SIZE_DP), dp(ORB_SIZE_DP))
        moveParamsToRest()

        val view = FloatingOrbView(windowContext, currentPersona(), this)
        windowManager.addView(view, orbParams)
        orbView = view
    }

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width,
        height,
        OVERLAY_TYPE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        // Makes (0, 0) the corner of exactly the area that usableArea() measures.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            fitInsetsTypes = safeInsets()
            isFitInsetsIgnoringVisibility = true
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun safeInsets(): Int = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()

    private fun usableArea(): OrbArea {
        val size = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(safeInsets())
            Point(
                metrics.bounds.width() - insets.left - insets.right,
                metrics.bounds.height() - insets.top - insets.bottom,
            )
        } else {
            resources.displayMetrics.let { Point(it.widthPixels, it.heightPixels) }
        }
        return OrbArea(size.x, size.y, orbSize = dp(ORB_SIZE_DP), margin = dp(EDGE_MARGIN_DP))
    }

    private fun moveParamsToRest() {
        val area = usableArea()
        orbParams.x = area.restingX(placement)
        orbParams.y = area.restingY(placement)
    }

    private fun updateOrbWindow() {
        val view = orbView ?: return
        if (view.isAttachedToWindow) windowManager.updateViewLayout(view, orbParams)
    }

    private fun removeWindow(view: View) {
        try {
            windowManager.removeViewImmediate(view)
        } catch (e: IllegalArgumentException) { // the system had already removed it
            Log.w(TAG, "Overlay view was already gone")
        }
    }

    private fun closeMenu() {
        menuView?.let(::removeWindow)
        menuView = null
    }

    private fun openMenu() {
        val menu = FloatingOrbMenu(
            context = windowContext,
            persona = currentPersona(),
            isRightEdge = placement.isRightEdge,
            actions = listOf(
                CapsuleArcItem("Chat", CapsuleArcTone.PRIMARY) { openApp(AppTab.CHAT) },
                CapsuleArcItem("Mic", CapsuleArcTone.PLAIN) { openApp(AppTab.CHAT, triggerVoice = true) },
                CapsuleArcItem("Tasks", CapsuleArcTone.PLAIN) { openApp(AppTab.ASSISTANT) },
                CapsuleArcItem("Hide", CapsuleArcTone.QUIET) { stopSelf() },
            ),
            onOutsideTouch = { event -> if (!isOnOrb(event)) closeMenu() },
        )
        menu.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val params = overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        val (x, y) = usableArea().menuPosition(
            orbX = orbParams.x,
            orbY = orbParams.y,
            menuWidth = menu.measuredWidth,
            menuHeight = menu.measuredHeight,
            gap = dp(EDGE_MARGIN_DP),
        )
        params.x = x
        params.y = y
        try {
            windowManager.addView(menu, params)
            menuView = menu
        } catch (e: RuntimeException) {
            Log.e(TAG, "Adding the menu window failed", e)
            fail("Android did not allow the orb menu: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Touches on the orb are left to the orb, which closes the menu itself. */
    private fun isOnOrb(event: MotionEvent): Boolean {
        val view = orbView ?: return false
        val corner = IntArray(2).also(view::getLocationOnScreen)
        return Rect(corner[0], corner[1], corner[0] + view.width, corner[1] + view.height)
            .contains(event.rawX.roundToInt(), event.rawY.roundToInt())
    }

    private fun openApp(tab: AppTab, triggerVoice: Boolean = false) {
        closeMenu()
        try {
            startActivity(WaifuIntents.buildMainIntent(this, tab, triggerVoice))
        } catch (e: RuntimeException) {
            Log.e(TAG, "Opening the app from the orb failed", e)
            Toast.makeText(this, "Android did not let the orb open the app.", Toast.LENGTH_LONG).show()
        }
    }

    // --- Orb gestures ---

    override fun onOrbTap() {
        snapAnimator?.end() // the menu needs the orb's final position
        if (menuView == null) openMenu() else closeMenu()
    }

    override fun onDragStart() {
        snapAnimator?.cancel()
        closeMenu()
        dragStartX = orbParams.x
        dragStartY = orbParams.y
    }

    override fun onDrag(dx: Float, dy: Float) {
        val area = usableArea()
        orbParams.x = area.clampX(dragStartX + dx.roundToInt())
        orbParams.y = area.clampY(dragStartY + dy.roundToInt())
        updateOrbWindow()
    }

    override fun onDragEnd() {
        val area = usableArea()
        placement = area.snap(orbParams.x, orbParams.y)
        prefs.edit()
            .putBoolean(KEY_RIGHT_EDGE, placement.isRightEdge)
            .putFloat(KEY_Y_FRACTION, placement.yFraction)
            .apply()
        // With animations turned off in system settings this jumps straight to the end.
        snapAnimator = ValueAnimator.ofInt(orbParams.x, area.restingX(placement)).apply {
            duration = SNAP_MS
            addUpdateListener {
                orbParams.x = it.animatedValue as Int
                updateOrbWindow()
            }
            start()
        }
    }

    override fun onScreenChanged() {
        mainHandler.post {
            if (orbView == null) return@post
            snapAnimator?.cancel()
            closeMenu()
            moveParamsToRest()
            updateOrbWindow()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        onScreenChanged()
    }

    private fun refreshPersona() {
        closeMenu() // it still has the old persona's colours
        orbView?.persona = currentPersona()
    }

    private fun currentPersona(): WaifuPersona =
        WaifuPersona.fromId(AppSettingsRepository(this).settings.value.activePersonaId)

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, windowContext.resources.displayMetrics).roundToInt()

    override fun onDestroy() {
        stateObserverJob?.cancel()
        stateObserverJob = null
        serviceScope.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        getSystemService(AppOpsManager::class.java).stopWatchingMode(overlayPermissionWatcher)
        snapAnimator?.cancel()
        closeMenu()
        orbView?.let(::removeWindow)
        orbView = null
        OrbState.onStopped()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FloatingOrbService"
        private const val CHANNEL_ID = "waifu_overlay"
        private const val NOTIFICATION_ID = 0x0B
        private const val ACTION_START = "com.phoesai.waifuagent.action.ORB_START"
        private const val ACTION_STOP = "com.phoesai.waifuagent.action.ORB_STOP"
        private const val ACTION_REFRESH_PERSONA = "com.phoesai.waifuagent.action.ORB_REFRESH_PERSONA"
        private const val PREFS_NAME = "waifu_orb_prefs"
        private const val KEY_RIGHT_EDGE = "is_right_edge"
        private const val KEY_Y_FRACTION = "y_fraction"
        private const val ORB_SIZE_DP = 56f
        private const val EDGE_MARGIN_DP = 6f
        private const val SNAP_MS = 180L
        private const val OVERLAY_TYPE = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        private const val OVERLAY_NEEDED_MESSAGE = "The orb needs \"Display over other apps\". Tap Grant Overlay first."

        private fun serviceIntent(context: Context, action: String) =
            Intent(context, FloatingOrbService::class.java).setAction(action)

        /**
         * Returns an error message, or null if Android accepted the start; [OrbState] then says whether the
         * orb really appeared. Uses startService() because the app is on screen here: a service started
         * with startForegroundService() crashes the app if it stops before startForeground(), which is
         * what the permission check in showOrb() has to do.
         */
        fun start(context: Context): String? {
            val error = if (!Settings.canDrawOverlays(context)) {
                OVERLAY_NEEDED_MESSAGE
            } else {
                try {
                    context.startService(serviceIntent(context, ACTION_START))
                    null
                } catch (e: IllegalStateException) { // includes ForegroundServiceStartNotAllowedException
                    Log.e(TAG, "Start not allowed", e)
                    "Android did not allow the orb to start: ${e.message ?: e.javaClass.simpleName}"
                } catch (e: SecurityException) {
                    Log.e(TAG, "Start rejected", e)
                    "Android rejected the orb service: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            OrbState.onError(error)
            return error
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOrbService::class.java))
        }

        /** Call after the persona changed. Does nothing while the orb is off. */
        fun refreshPersona(context: Context) {
            if (!OrbState.state.value.isRunning) return
            try {
                context.startService(serviceIntent(context, ACTION_REFRESH_PERSONA))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Orb colours not refreshed: ${e.message}")
            }
        }
    }
}
