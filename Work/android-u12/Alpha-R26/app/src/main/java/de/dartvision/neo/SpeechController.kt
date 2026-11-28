package de.dartvision.neo

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import de.dartvision.neo.domain.Hit
import de.dartvision.neo.domain.SpeechProfile
import java.util.Locale

internal fun isInstalledGermanVoice(voice: Voice): Boolean =
    voice.locale.language == Locale.GERMAN.language && !voice.isNetworkConnectionRequired &&
        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty()

class SpeechController internal constructor(
    context: Context,
    engineName: String?,
    private val progress: UtteranceProgressListener?,
    private val connected: ((SpeechController, Boolean) -> Unit)? = null,
) {
    constructor(context: Context) : this(context, null, null)

    private data class PendingLine(val text: String, val urgent: Boolean)

    private val main = Handler(Looper.getMainLooper())
    private val queued = ArrayDeque<PendingLine>()
    private var connecting = true
    private var ready = false
    private var closed = false
    private var requestedVoice: String? = null
    private var activeVoiceName: String? = null
    private var utterance = 0L
    private val connectionTimeout = Runnable { finishConnection(TextToSpeech.ERROR) }
    private val tts = TextToSpeech(context.applicationContext, { status ->
        main.post { finishConnection(status) }
    }, engineName)
    var profile: SpeechProfile = SpeechProfile.LIVING_ROOM

    init {
        main.postDelayed(connectionTimeout, 12_000L)
    }

    fun prepareVoice(name: String?) {
        requestedVoice = name
        if (name != null && ready) setVoice(name)
    }

    private fun finishConnection(status: Int) {
        if (closed || !connecting) return
        main.removeCallbacks(connectionTimeout)
        connecting = false
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            progress?.let { tts.setOnUtteranceProgressListener(it) }
            val choices = voices().sortedWith(compareBy<Voice> { it.name != requestedVoice }
                .thenBy { it.locale != Locale.GERMANY }
                .thenByDescending { it.quality }
                .thenBy { it.name })
            choices.any { selectVoice(it) }
        }
        while (queued.isNotEmpty()) {
            val line = queued.removeFirst()
            say(line.text, line.urgent)
        }
        connected?.invoke(this, activeVoiceName != null)
    }

    fun engines(): List<TextToSpeech.EngineInfo> =
        try {
            tts.engines.orEmpty().filter { it.name.isNotBlank() }.distinctBy { it.name }
        } catch (_: RuntimeException) {
            emptyList()
        }

    fun voices(): List<Voice> {
        if (!ready || closed) return emptyList()
        return try {
            tts.voices.orEmpty().filter(::isInstalledGermanVoice).sortedBy(Voice::getName)
        } catch (_: RuntimeException) {
            emptyList()
        }
    }

    fun setVoice(name: String): Boolean {
        val voice = voices().firstOrNull { it.name == name } ?: return false
        if (!selectVoice(voice)) return false
        requestedVoice = name
        return true
    }

    private fun selectVoice(voice: Voice): Boolean {
        return try {
            val active = if (tts.setVoice(voice) == TextToSpeech.SUCCESS) tts.voice else null
            if (active?.name != voice.name || !isInstalledGermanVoice(active)) return false
            activeVoiceName = active.name
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    fun say(text: String, urgent: Boolean = false) {
        if (closed) return
        if (connecting) {
            if (urgent) queued.clear()
            if (queued.size < 5) queued.addLast(PendingLine(text, urgent))
            return
        }
        val selected = activeVoiceName ?: return
        try {
            val current = tts.voice
            if (current?.name != selected || !isInstalledGermanVoice(current)) return
            // Android queues setVoice on the synthesis thread. Flush before reloading it
            // so an urgent first line cannot discard the pending voice selection.
            if (urgent && (tts.stop() != TextToSpeech.SUCCESS || !selectVoice(current))) {
                activeVoiceName = null
                Log.w("DartVisionNEO", "TTS could not prepare the urgent offline utterance")
                return
            }
            if (tts.speak(text, TextToSpeech.QUEUE_ADD, null, "neo-${++utterance}") != TextToSpeech.SUCCESS) {
                Log.w("DartVisionNEO", "TTS rejected the queued utterance")
            }
        } catch (_: RuntimeException) {
            activeVoiceName = null
        }
    }

    fun preview() = say(profile.preview(), true)
    fun turn(name: String) = say("$name, du bist dran!", true)
    fun throwResult(hit: Hit, earlierDarts: List<Hit>) = say(profile.hitLine(hit, earlierDarts))

    fun close() {
        if (closed) return
        closed = true
        main.removeCallbacks(connectionTimeout)
        queued.clear()
        // A failing engine must not prevent the independent release attempt.
        try {
            tts.stop()
        } catch (_: RuntimeException) {
            Log.w("DartVisionNEO", "TTS stop failed")
        }
        try {
            tts.shutdown()
        } catch (_: RuntimeException) {
            Log.w("DartVisionNEO", "TTS shutdown failed")
        }
    }
}
