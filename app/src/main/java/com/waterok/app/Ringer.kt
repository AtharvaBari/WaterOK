package com.waterok.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * Plays the device alarm sound on loop. Silences itself the moment the user
 * touches a volume key (detected via a content observer on system settings)
 * or the power button (detected via [Intent.ACTION_SCREEN_OFF]).
 *
 * The lock overlay stays up — only the audio stops.
 */
class Ringer(private val ctx: Context) {

    private var player: MediaPlayer? = null
    private var observer: ContentObserver? = null
    private var screenOffReceiver: BroadcastReceiver? = null
    private var onSilenced: (() -> Unit)? = null

    private val audio: AudioManager by lazy {
        ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    private var baselineVolume: Int = -1

    fun start(onSilenced: () -> Unit = {}) {
        if (player != null) return
        this.onSilenced = onSilenced

        val uri = pickAlarmUri() ?: return
        baselineVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)

        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            try {
                setDataSource(ctx, uri)
                isLooping = true
                prepare()
                start()
            } catch (_: Throwable) {
                release()
                return@apply
            }
        }

        registerVolumeObserver()
        registerScreenOffReceiver()
    }

    fun stop() {
        unregisterVolumeObserver()
        unregisterScreenOffReceiver()
        player?.let { p ->
            try { if (p.isPlaying) p.stop() } catch (_: Throwable) {}
            try { p.release() } catch (_: Throwable) {}
        }
        player = null
    }

    private fun silence() {
        if (player == null) return
        val cb = onSilenced
        stop()
        cb?.invoke()
    }

    private fun pickAlarmUri(): Uri? =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    private fun registerVolumeObserver() {
        val handler = Handler(Looper.getMainLooper())
        observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                val now = audio.getStreamVolume(AudioManager.STREAM_ALARM)
                if (now != baselineVolume) silence()
            }
        }
        ctx.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI, true, observer!!
        )
    }

    private fun unregisterVolumeObserver() {
        observer?.let {
            try { ctx.contentResolver.unregisterContentObserver(it) } catch (_: Throwable) {}
        }
        observer = null
    }

    private fun registerScreenOffReceiver() {
        screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { silence() }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            ctx.registerReceiver(screenOffReceiver, filter)
        }
    }

    private fun unregisterScreenOffReceiver() {
        screenOffReceiver?.let {
            try { ctx.unregisterReceiver(it) } catch (_: Throwable) {}
        }
        screenOffReceiver = null
    }
}
