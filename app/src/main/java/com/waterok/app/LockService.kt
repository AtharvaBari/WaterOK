package com.waterok.app

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class LockService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wm: WindowManager? = null
    private var overlayView: View? = null
    private var owner: OverlayLifecycleOwner? = null
    private val lockedSince = mutableStateOf(0L)
    private var tickJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var ringer: Ringer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(WaterOkApp.NOTIF_FOREGROUND_ID, buildNotification())
        when (intent?.action) {
            ACTION_LOCK -> showOverlay()
            ACTION_START_CAMERA -> startCamera()
            ACTION_UNLOCK -> dismissAndReschedule(skipped = false)
            ACTION_SKIP -> dismissAndReschedule(skipped = true)
            ACTION_STOP -> {
                hideOverlay()
                AlarmScheduler.cancel(this)
                TimerNotifier.cancel(this)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startCamera() {
        // Tear the overlay down so CameraActivity is actually visible.
        hideOverlay()
        val i = Intent(this, CameraActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(i)
    }

    private fun showOverlay() {
        if (overlayView != null) return
        if (!Settings.canDrawOverlays(this)) {
            // Without the permission we can't lock the phone; bail.
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        lockedSince.value = System.currentTimeMillis()
        wakeUp()

        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        this.owner = owner

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                com.waterok.app.ui.WaterOkTheme {
                    com.waterok.app.ui.LockScreen(
                        lockedSinceMs = lockedSince.value,
                        onVerify = {
                            val i = Intent(this@LockService, LockService::class.java)
                                .setAction(ACTION_START_CAMERA)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                                startForegroundService(i) else startService(i)
                        }
                    )
                }
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }

        try {
            wm?.addView(composeView, params)
            overlayView = composeView
            owner.onStart()
            owner.onResume()
        } catch (_: Throwable) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        // Periodically nudge the view to the top in case another overlay tries to cover it.
        tickJob?.cancel()
        tickJob = scope.launch {
            while (true) {
                delay(5_000)
                overlayView?.let { v ->
                    try { wm?.updateViewLayout(v, params) } catch (_: Throwable) {}
                }
            }
        }

        // Start the alarm ring. Volume up/down or power button silences it
        // but the overlay stays — only a verified photo (or 3-strike skip)
        // actually dismisses the lock.
        ringer = Ringer(this).also { it.start() }
    }

    private fun hideOverlay() {
        tickJob?.cancel(); tickJob = null
        ringer?.stop(); ringer = null
        overlayView?.let {
            try { wm?.removeView(it) } catch (_: Throwable) {}
        }
        overlayView = null
        owner?.onDestroy()
        owner = null
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun dismissAndReschedule(skipped: Boolean) {
        hideOverlay()
        scope.launch {
            Prefs.recordDrink(this@LockService, skipped = skipped)
            val enabled = Prefs.enabled(this@LockService).first()
            if (enabled) {
                val interval = Prefs.intervalMs(this@LockService).first()
                AlarmScheduler.scheduleNext(this@LockService, interval)
                postUnlockNotification(skipped, interval)
                TimerNotifier.refreshSuspending(this@LockService)
            } else {
                TimerNotifier.cancel(this@LockService)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun postUnlockNotification(skipped: Boolean, intervalMs: Long) {
        val nm = androidx.core.app.NotificationManagerCompat.from(this)
        if (!nm.areNotificationsEnabled()) return
        val mins = (intervalMs / 60000).coerceAtLeast(1)
        val title = if (skipped) "Skipped this round" else "Nice — you drank water"
        val text = "Next reminder in ${mins}m"
        val tap = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, WaterOkApp.NOTIF_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try { nm.notify(UNLOCK_NOTIF_ID, notif) } catch (_: SecurityException) {}
    }

    private fun wakeUp() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "WaterOk:lock"
        ).apply { acquire(30_000L) }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, WaterOkApp.NOTIF_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(getString(R.string.notif_running_title))
            .setContentText(getString(R.string.notif_running_text))
            .setOngoing(true)
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        hideOverlay()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_LOCK = "com.waterok.app.LOCK"
        const val ACTION_START_CAMERA = "com.waterok.app.START_CAMERA"
        const val ACTION_UNLOCK = "com.waterok.app.UNLOCK"
        const val ACTION_SKIP = "com.waterok.app.SKIP"
        const val ACTION_STOP = "com.waterok.app.STOP_SERVICE"

        private const val UNLOCK_NOTIF_ID = 4712

        fun unlock(ctx: Context) = sendAction(ctx, ACTION_UNLOCK)
        fun skip(ctx: Context) = sendAction(ctx, ACTION_SKIP)
        fun relock(ctx: Context) = sendAction(ctx, ACTION_LOCK)

        private fun sendAction(ctx: Context, action: String) {
            val i = Intent(ctx, LockService::class.java).apply { this.action = action }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }
    }
}

private class OverlayLifecycleOwner :
    LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    fun onStart() { lifecycleRegistry.currentState = Lifecycle.State.STARTED }
    fun onResume() { lifecycleRegistry.currentState = Lifecycle.State.RESUMED }
    fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
    }
}
