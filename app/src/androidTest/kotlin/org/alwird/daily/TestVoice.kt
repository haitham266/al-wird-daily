package org.alwird.daily

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import java.util.Locale

/** A speech engine that "speaks" Arabic in silence, as long as a real voice would take at five times the speed. */
class TestVoice : TextToSpeechService() {
    private fun level(lang: String?) = if (lang == "ara" || lang == "ar") TextToSpeech.LANG_AVAILABLE else TextToSpeech.LANG_NOT_SUPPORTED
    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?) = level(lang)
    override fun onGetLanguage() = arrayOf("ara", "", "")
    override fun onLoadLanguage(lang: String?, country: String?, variant: String?) = level(lang)
    override fun onGetVoices() = mutableListOf(Voice("ar-test", Locale.forLanguageTag("ar"), Voice.QUALITY_HIGH, Voice.LATENCY_LOW, false, emptySet()), Voice("ar-test-net", Locale.forLanguageTag("ar"), Voice.QUALITY_HIGH, Voice.LATENCY_LOW, true, emptySet()))
    override fun onIsValidVoiceName(name: String?) = if (name?.startsWith("ar-test") == true) TextToSpeech.SUCCESS else TextToSpeech.ERROR
    override fun onLoadVoice(name: String?) = onIsValidVoiceName(name)
    override fun onGetDefaultVoiceNameFor(lang: String?, country: String?, variant: String?) = "ar-test"
    override fun onStop() {}
    override fun onSynthesizeText(request: SynthesisRequest, callback: SynthesisCallback) {
        val text = request.charSequenceText.toString()
        println("VOICE ${text.length}: ${text.take(60)}")
        callback.start(16000, AudioFormat.ENCODING_PCM_16BIT, 1)
        val silence = ByteArray(minOf(3200, callback.maxBufferSize))
        repeat((text.length * 16 * 32 / silence.size).coerceAtLeast(1)) { if (callback.audioAvailable(silence, 0, silence.size) != TextToSpeech.SUCCESS) return }
        callback.done()
    }
}
