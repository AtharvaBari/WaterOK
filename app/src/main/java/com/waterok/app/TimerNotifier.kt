package com.waterok.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Posts (and refreshes) a persistent, low-importance notification that shows
 * a live countdown to the next drink. Uses the system chronometer so we don't
 * need to repost every second — Android updates the visible digits itself.
 *
 * Call [refresh] after any state change that affects the timer (enable/disable,
 * record drink, interval pick, sleep change). Call [cancel] to remove the
 * notification entirely.
 */
object TimerNotifier {

    private val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())

    fun refresh(ctx: Context) {
        CoroutineScope(Dispatchers.Default).launch { refreshSuspending(ctx) }
    }

    suspend fun refreshSuspending(ctx: Context) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!Prefs.enabled(ctx).first()) {
            try { nm.cancel(WaterOkApp.NOTIF_TIMER_ID) } catch (_: SecurityException) {}
            return
        }

        val interval = Prefs.intervalMs(ctx).first()
        val lastDrink = Prefs.lastDrinkAt(ctx).first()
        val sleepOn = Prefs.sleepEnabled(ctx).first()
        val sleepStart = Prefs.sleepStartMin(ctx).first()
        val sleepEnd = Prefs.sleepEndMin(ctx).first()
        val now = System.currentTimeMillis()

        val asleep = sleepOn && SleepWindow.isInside(now, sleepStart, sleepEnd)
        val nextDueAt = if (lastDrink > 0) lastDrink + interval else now + interval
        val target = if (asleep) SleepWindow.nextWakeAfter(now, sleepEnd) else nextDueAt

        val title = if (asleep) "Sleep mode" else "Next drink"
        val subtitle = if (asleep) {
            "Wakes around ${timeFmt.format(Date(target))}"
        } else {
            "Drink water — interval ${humanInterval(interval)}"
        }

        val tap = PendingIntent.getActivity(
            ctx, 2,
            Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(ctx, WaterOkApp.TIMER_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(target)
            .setContentIntent(tap)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        try {
            nm.notify(WaterOkApp.NOTIF_TIMER_ID, notif)
        } catch (_: SecurityException) {
            // Missing POST_NOTIFICATIONS — Home screen surfaces this.
        }
    }

    fun cancel(ctx: Context) {
        try {
            NotificationManagerCompat.from(ctx).cancel(WaterOkApp.NOTIF_TIMER_ID)
        } catch (_: SecurityException) {}
    }

    private fun humanInterval(ms: Long): String {
        val s = ms / 1000
        return when {
            s < 60 -> "${s}s"
            s < 3600 -> "${s / 60}m"
            s % 3600 == 0L -> "${s / 3600}h"
            else -> "%.1fh".format(s / 3600.0)
        }
    }
}
