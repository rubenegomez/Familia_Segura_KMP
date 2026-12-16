package com.familiasegura.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.familiasegura.app.R

object SosAlarmPlayer {
    private const val PREFS_NAME = "familia_segura_secure_prefs"
    private const val KEY_SOUND_ENABLED = "sound_enabled_pref"

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var activeCritical = false
    private var pendingRunnable: Runnable? = null

    private fun isSoundEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SOUND_ENABLED, true)
    }

    fun playTravelChimeOnly(context: Context) {
        val appCtx = context.applicationContext
        handler.post {
            if (activeCritical) return@post
            stopInternal()
            if (!isSoundEnabled(appCtx)) return@post
            playRawOnce(
                context = appCtx,
                rawResId = R.raw.viaje_chime,
                isCritical = false,
            ) {}
        }
    }

    fun playTravelNotice(context: Context, spokenText: String) {
        val appCtx = context.applicationContext
        handler.post {
            stopInternal()
            if (!isSoundEnabled(appCtx)) return@post
            playRawOnce(
                context = appCtx,
                rawResId = R.raw.viaje_chime,
                isCritical = false,
            ) {
                scheduleRunnable(150L) {
                    AndroidVoiceAnnouncer.speak(appCtx, spokenText, isCritical = false)
                }
            }
        }
    }

    fun startCriticalAlarm(context: Context, spokenText: String) {
        val appCtx = context.applicationContext
        handler.post {
            stopInternal()
            if (!isSoundEnabled(appCtx)) return@post
            activeCritical = true
            runCriticalCycle(appCtx, spokenText)
        }
    }

    private fun runCriticalCycle(context: Context, spokenText: String) {
        if (!activeCritical || !isSoundEnabled(context)) return
        playRawOnce(
            context = context,
            rawResId = R.raw.sos_siren,
            isCritical = true,
        ) {
            if (!activeCritical) return@playRawOnce
            scheduleRunnable(400L) {
                if (!activeCritical) return@scheduleRunnable
                AndroidVoiceAnnouncer.speak(context, spokenText, isCritical = true)
                scheduleRunnable(3500L) {
                    if (activeCritical) {
                        runCriticalCycle(context, spokenText)
                    }
                }
            }
        }
    }

    private fun playRawOnce(
        context: Context,
        rawResId: Int,
        isCritical: Boolean,
        onDone: () -> Unit,
    ) {
        releasePlayer()
        val uri = Uri.parse("android.resource://${context.packageName}/$rawResId")
        val attrs = AudioAttributes.Builder()
            .setUsage(if (isCritical) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                setOnCompletionListener {
                    releasePlayer()
                    onDone()
                }
                setOnErrorListener { _, _, _ ->
                    releasePlayer()
                    onDone()
                    true
                }
                prepare()
                start()
            }
        }.getOrNull()

        if (player == null) {
            onDone()
        } else {
            mediaPlayer = player
        }
    }

    private fun scheduleRunnable(delayMs: Long, block: () -> Unit) {
        pendingRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable { block() }
        pendingRunnable = r
        handler.postDelayed(r, delayMs)
    }

    fun stop() {
        handler.post { stopInternal() }
    }

    private fun stopInternal() {
        activeCritical = false
        pendingRunnable?.let { handler.removeCallbacks(it) }
        pendingRunnable = null
        releasePlayer()
        AndroidVoiceAnnouncer.stop()
    }

    private fun releasePlayer() {
        runCatching {
            mediaPlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.release()
            }
        }
        mediaPlayer = null
    }
}
