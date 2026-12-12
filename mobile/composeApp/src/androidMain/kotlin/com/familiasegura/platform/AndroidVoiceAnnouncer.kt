package com.familiasegura.platform

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import java.util.Locale

object AndroidVoiceAnnouncer {
    private const val PREFS_NAME = "familia_segura_secure_prefs"
    private const val KEY_SOUND_ENABLED = "sound_enabled_pref"

    private var tts: TextToSpeech? = null
    private var ready: Boolean = false
    private var pendingText: String? = null
    private var pendingCritical: Boolean = false

    fun speak(context: Context, text: String, isCritical: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_SOUND_ENABLED, true)) return
        val clean = text.trim()
        if (clean.isEmpty()) return

        pendingText = clean
        pendingCritical = isCritical
        val existing = tts
        if (existing != null && ready) {
            speakInternal(existing, clean, isCritical)
            return
        }

        if (existing == null) {
            val appCtx = context.applicationContext
            var instance: TextToSpeech? = null
            instance = TextToSpeech(appCtx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = instance ?: return@TextToSpeech
                    val ar = Locale("es", "AR")
                    val res = engine.setLanguage(ar)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale("es"))
                    }
                    ready = true
                    val queued = pendingText
                    if (!queued.isNullOrBlank()) {
                        speakInternal(engine, queued, pendingCritical)
                        pendingText = null
                    }
                }
            }
            tts = instance
        }
    }

    private fun speakInternal(engine: TextToSpeech, text: String, isCritical: Boolean) {
        val attrs = AudioAttributes.Builder()
            .setUsage(if (isCritical) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        engine.setAudioAttributes(attrs)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "familia_alert_${System.currentTimeMillis()}")
    }

    fun stop() {
        pendingText = null
        runCatching { tts?.stop() }
    }
}
