package com.familiasegura.platform

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

object AndroidVoiceAnnouncer {
    private const val PREFS_NAME = "familia_segura_secure_prefs"
    private const val KEY_SOUND_ENABLED = "sound_enabled_pref"
    private const val GOOGLE_TTS_PKG = "com.google.android.tts"

    private var tts: TextToSpeech? = null
    private var ready: Boolean = false
    private var pendingText: String? = null
    private var pendingCritical: Boolean = false

    fun speak(context: Context, text: String, isCritical: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_SOUND_ENABLED, true)) return
        val clean = sanitizeForSpeech(text)
        if (clean.isEmpty()) return

        pendingText = clean
        pendingCritical = isCritical
        val existing = tts
        if (existing != null && ready) {
            speakInternal(existing, clean)
            return
        }

        if (existing == null) {
            val appCtx = context.applicationContext
            val preferGoogle = hasPackage(appCtx, GOOGLE_TTS_PKG)
            createEngine(appCtx, enginePkg = if (preferGoogle) GOOGLE_TTS_PKG else null, allowFallback = preferGoogle)
        }
    }

    private fun createEngine(appCtx: Context, enginePkg: String?, allowFallback: Boolean) {
        var instance: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = instance ?: return@OnInitListener
                configureSpanishNaturalVoice(engine)
                ready = true
                val queued = pendingText
                if (!queued.isNullOrBlank()) {
                    speakInternal(engine, queued)
                    pendingText = null
                }
            } else if (allowFallback && enginePkg != null) {
                runCatching { instance?.shutdown() }
                tts = null
                ready = false
                createEngine(appCtx, enginePkg = null, allowFallback = false)
            }
        }
        instance = if (enginePkg != null) {
            TextToSpeech(appCtx, listener, enginePkg)
        } else {
            TextToSpeech(appCtx, listener)
        }
        tts = instance
    }

    private fun configureSpanishNaturalVoice(engine: TextToSpeech) {
        val candidates = listOf(
            Locale("es", "AR"),
            Locale("es", "US"),
            Locale("es", "MX"),
            Locale("es", "ES"),
            Locale("es"),
        )
        for (loc in candidates) {
            val res = engine.setLanguage(loc)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                break
            }
        }
        runCatching {
            val spanishVoices = engine.voices
                ?.filter { !it.isNetworkConnectionRequired && it.locale.language.equals("es", ignoreCase = true) }
                .orEmpty()
            val best = spanishVoices.maxByOrNull { voiceScore(it) }
            if (best != null) {
                engine.voice = best
            }
        }
        // Anular valores extremos del sistema (como tts_default_pitch=293 en Samsung)
        engine.setPitch(1.0f)
        engine.setSpeechRate(0.95f)
    }

    private fun voiceScore(voice: Voice): Int {
        val countryBonus = when (voice.locale.country.uppercase()) {
            "AR" -> 400
            "US" -> 300
            "MX" -> 250
            "ES" -> 200
            else -> 100
        }
        return countryBonus + voice.quality
    }

    private fun speakInternal(engine: TextToSpeech, text: String) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        engine.setAudioAttributes(attrs)
        engine.setPitch(1.0f)
        engine.setSpeechRate(0.95f)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "familia_alert_${System.currentTimeMillis()}")
    }

    private fun sanitizeForSpeech(raw: String): String {
        return raw
            .replace("—", ", ")
            .replace(" - ", ", ")
            .replace(Regex("\\bSOS\\b"), "S O S")
            .trim()
    }

    private fun hasPackage(context: Context, pkg: String): Boolean {
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    fun stop() {
        pendingText = null
        runCatching { tts?.stop() }
    }
}
