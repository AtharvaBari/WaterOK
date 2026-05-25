package com.waterok.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val enabled = Prefs.enabled(ctx).first()
                if (enabled) {
                    val interval = Prefs.intervalMs(ctx).first()
                    AlarmScheduler.scheduleNext(ctx, interval)
                    TimerNotifier.refreshSuspending(ctx)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
