package com.waterok.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

class WaterOkApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                NOTIF_CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                TIMER_CHANNEL_ID,
                "Hydration timer",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Live countdown to your next drink."
                setShowBadge(false)
            }
        )
    }

    companion object {
        const val NOTIF_CHANNEL_ID = "waterok.hydration"
        const val TIMER_CHANNEL_ID = "waterok.timer"
        const val NOTIF_FOREGROUND_ID = 4711
        const val NOTIF_TIMER_ID = 4713
    }
}
