package com.waterok.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val enabled = Prefs.enabled(ctx).first()
                if (!enabled) return@launch

                val sleepOn = Prefs.sleepEnabled(ctx).first()
                if (sleepOn) {
                    val start = Prefs.sleepStartMin(ctx).first()
                    val end = Prefs.sleepEndMin(ctx).first()
                    val now = System.currentTimeMillis()
                    if (SleepWindow.isInside(now, start, end)) {
                        AlarmScheduler.scheduleAt(ctx, SleepWindow.nextWakeAfter(now, end))
                        TimerNotifier.refreshSuspending(ctx)
                        return@launch
                    }
                }

                val svc = Intent(ctx, LockService::class.java).apply {
                    action = LockService.ACTION_LOCK
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(svc)
                else ctx.startService(svc)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.waterok.app.ACTION_FIRE_REMINDER"
    }
}
