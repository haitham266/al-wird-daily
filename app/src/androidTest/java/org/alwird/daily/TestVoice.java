package org.alwird.daily;

import android.media.AudioFormat;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * A speech engine that "speaks" Arabic in silence, a few times faster than a real voice.
 * In Java, because the test package has no Kotlin runtime of its own.
 */
public class TestVoice extends TextToSpeechService {
    private static int level(String lang) { return "ara".equals(lang) || "ar".equals(lang) ? TextToSpeech.LANG_AVAILABLE : TextToSpeech.LANG_NOT_SUPPORTED; }
    @Override protected int onIsLanguageAvailable(String lang, String country, String variant) { return level(lang); }
    @Override protected String[] onGetLanguage() { return new String[] {"ara", "", ""}; }
    @Override protected int onLoadLanguage(String lang, String country, String variant) { return level(lang); }
    @Override public List<Voice> onGetVoices() {
        List<Voice> l = new ArrayList<>();
        l.add(new Voice("ar-test", Locale.forLanguageTag("ar"), Voice.QUALITY_HIGH, Voice.LATENCY_LOW, false, new HashSet<String>()));
        l.add(new Voice("ar-test-net", Locale.forLanguageTag("ar"), Voice.QUALITY_HIGH, Voice.LATENCY_LOW, true, new HashSet<String>()));
        return l;
    }
    @Override public int onIsValidVoiceName(String name) { return name != null && name.startsWith("ar-test") ? TextToSpeech.SUCCESS : TextToSpeech.ERROR; }
    @Override public int onLoadVoice(String name) { return onIsValidVoiceName(name); }
    @Override public String onGetDefaultVoiceNameFor(String lang, String country, String variant) { return "ar-test"; }
    private volatile boolean stopped;
    @Override protected void onStop() { stopped = true; }
    @Override protected void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        stopped = false;
        String text = request.getCharSequenceText().toString();
        System.out.println("VOICE rate " + request.getSpeechRate() + " " + text.length() + ": " + text.substring(0, Math.min(60, text.length())));
        callback.start(16000, AudioFormat.ENCODING_PCM_16BIT, 1);
        byte[] silence = new byte[Math.min(3200, callback.getMaxBufferSize())];
        for (int i = 0; i < Math.max(1, text.length() * 16 * 32 / silence.length); i++) {
            if (stopped || callback.audioAvailable(silence, 0, silence.length) != TextToSpeech.SUCCESS) return;
        }
        callback.done();
    }
}
