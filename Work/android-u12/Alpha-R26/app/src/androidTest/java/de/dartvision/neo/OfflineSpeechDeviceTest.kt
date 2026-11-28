package de.dartvision.neo

import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.Hit
import de.dartvision.neo.domain.SpeechProfile
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineSpeechDeviceTest {
    @Test fun rejectsNetworkMissingAndNonGermanVoices() {
        fun voice(locale: Locale, network: Boolean, features: Set<String> = emptySet()) =
            Voice("candidate", locale, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, network, features)
        assertTrue(isInstalledGermanVoice(voice(Locale.GERMANY, false)))
        assertFalse(isInstalledGermanVoice(voice(Locale.GERMANY, true)))
        assertFalse(isInstalledGermanVoice(voice(Locale.GERMANY, false, setOf(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))))
        assertFalse(isInstalledGermanVoice(voice(Locale.UK, false)))
    }

    @Test fun synthesizesAGermanTurnNoticeWithTheVerifiedOfflineEngine() {
        val engine = InstrumentationRegistry.getArguments().getString("neoTtsEngine")
        assumeTrue("Explicit offline engine required for this emulator test", engine != null)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val completed = CountDownLatch(1)
        val failures = AtomicInteger()
        val begins = AtomicInteger()
        val audioBytes = AtomicInteger()
        val progress = object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) { begins.incrementAndGet() }
            override fun onDone(utteranceId: String) { completed.countDown() }
            @Deprecated("Android TTS listener also supports the error-code overload")
            override fun onError(utteranceId: String) {
                failures.incrementAndGet()
                completed.countDown()
            }
            override fun onAudioAvailable(utteranceId: String, audio: ByteArray) {
                audioBytes.addAndGet(audio.size)
            }
        }
        lateinit var speech: SpeechController
        instrumentation.runOnMainSync {
            speech = SpeechController(instrumentation.targetContext, checkNotNull(engine), progress)
        }
        try {
            val limit = SystemClock.elapsedRealtime() + 20_000
            var voices = emptyList<Voice>()
            while (voices.isEmpty() && SystemClock.elapsedRealtime() < limit) {
                instrumentation.runOnMainSync { voices = speech.voices() }
                if (voices.isEmpty()) SystemClock.sleep(120)
            }
            assertTrue("No installed German voice exposed by $engine", voices.isNotEmpty())
            instrumentation.runOnMainSync {
                assertTrue(voices.all(::isInstalledGermanVoice))
                assertTrue(speech.setVoice(voices.first().name))
                speech.turn("Alex")
            }
            assertTrue("German turn notice did not finish", completed.await(18, TimeUnit.SECONDS))
            assertEquals(0, failures.get())
            assertEquals(1, begins.get())
            assertTrue("Engine did not return synthesized PCM", audioBytes.get() > 1000)
            Log.i("NeoSpeechTest", "engine=$engine voices=${voices.size} starts=${begins.get()} pcmBytes=${audioBytes.get()}")
        } finally {
            instrumentation.runOnMainSync { speech.close() }
        }
    }

    @Test fun allThreeProfilesSynthesizeTheirPreviewAndHits() {
        val engine = InstrumentationRegistry.getArguments().getString("neoTtsEngine")
        assumeTrue("Explicit offline engine required for this emulator test", engine != null)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        data class Audio(val id: String, val size: Int, val sha256: String)
        val completed = LinkedBlockingQueue<Audio>()
        val progress = object : UtteranceProgressListener() {
            private val digest = MessageDigest.getInstance("SHA-256")
            private var size = 0

            @Synchronized
            override fun onAudioAvailable(utteranceId: String, audio: ByteArray) {
                digest.update(audio)
                size += audio.size
            }

            @Synchronized
            override fun onDone(utteranceId: String) {
                completed.add(Audio(utteranceId, size, digest.digest().joinToString("") { "%02x".format(it) }))
                size = 0
            }

            override fun onStart(utteranceId: String) = Unit

            @Deprecated("Android TTS listener also supports the error-code overload")
            override fun onError(utteranceId: String) {
                completed.add(Audio(utteranceId, 0, "error"))
            }

            override fun onStop(utteranceId: String, interrupted: Boolean) {
                completed.add(Audio(utteranceId, 0, "stopped"))
            }
        }
        lateinit var speech: SpeechController
        instrumentation.runOnMainSync {
            speech = SpeechController(instrumentation.targetContext, checkNotNull(engine), progress)
            // Queue the first urgent preview before the controller can receive onInit.
            speech.profile = SpeechProfile.TOURNAMENT
            speech.preview()
        }
        try {
            UiTestWait.until(instrumentation, "installed German offline voice", timeoutMs = 20_000) {
                speech.voices().isNotEmpty()
            }
            var sequence = 0
            fun record(profile: SpeechProfile, action: String, speak: () -> Unit): Audio {
                instrumentation.runOnMainSync {
                    speech.profile = profile
                    speak()
                }
                val result = completed.poll(10, TimeUnit.SECONDS)
                    ?: error("No speech result for ${profile.name} $action")
                assertEquals("neo-${++sequence}", result.id)
                assertTrue("No synthesized PCM for ${profile.name} $action (${result.sha256})", result.size > 1000)
                Log.i("NeoSpeechTest", "profile=${profile.name} event=$action id=${result.id} " +
                    "pcmBytes=${result.size} sha256=${result.sha256}")
                return result
            }
            val previews = SpeechProfile.entries.map { profile ->
                record(profile, "preview") { if (profile != SpeechProfile.TOURNAMENT) speech.preview() }
            }
            assertEquals(3, previews.map { it.sha256 }.toSet().size)
            assertTrue(previews.zipWithNext().all { (first, second) -> second.size > first.size })

            val single = Hit.single(20)
            val triple = Hit.triple(20)
            val concise = record(SpeechProfile.TOURNAMENT, "single") { speech.throwResult(single, emptyList()) }
            val full = record(SpeechProfile.LIVING_ROOM, "single") { speech.throwResult(single, emptyList()) }
            assertTrue("Complete single notice should be longer", full.size > concise.size)
            val normal = record(SpeechProfile.LIVING_ROOM, "triple") { speech.throwResult(triple, emptyList()) }
            val highlight = record(SpeechProfile.PARTY, "triple") { speech.throwResult(triple, listOf(single)) }
            val repeated = record(SpeechProfile.PARTY, "triple_after_highlight") { speech.throwResult(triple, listOf(triple)) }
            assertTrue("Highlight should add audible output", highlight.size > 1.3 * normal.size)
            // eSpeak can vary by a few samples for the same phrase.
            assertEquals(normal.size.toDouble(), repeated.size.toDouble(), normal.size * 0.01)
            assertTrue("Unexpected extra speech output", completed.isEmpty())
        } finally {
            instrumentation.runOnMainSync { speech.close() }
        }
    }
}
