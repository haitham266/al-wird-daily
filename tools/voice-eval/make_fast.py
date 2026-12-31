"""Fast, loud, connected dhikr at the pace people really use (about 0.45 to 0.8 s each)."""
import os, sys
import numpy as np
import make_eval as m  # noqa: provides voices and helpers after building the main set

FAST = {'أستغفر الله': 'أَسْتَغْفِرُ اللَّهْ', 'سبحان الله': 'سُبْحَانَ اللَّهْ', 'الحمد لله': 'الْحَمْدُ لِلَّهْ', 'الله أكبر': 'اللَّهُ أَكْبَرْ', 'لا إله إلا الله': 'لَا إِلَهَ إِلَّا اللَّهْ'}

def tempo(w, f):
    p = m.subprocess.run(['ffmpeg', '-v', 'error', '-f', 'f32le', '-ar', '16000', '-ac', '1', '-i', '-', '-af', f'atempo={f}', '-f', 'f32le', '-'], input=w.astype(np.float32).tobytes(), capture_output=True, check=True)
    return np.frombuffer(p.stdout, np.float32).copy()

def level(w, db):
    e = np.sqrt((w[np.abs(w) > .005] ** 2).mean())
    return np.clip(w * 10 ** (db / 20) / e, -1, 1)

def build():
    for v, tts in m.voices.items():
        for t, spoken in FAST.items():
            base = m.trim(m.say(tts, ' '.join([spoken] * 5), 1.4))
            for pace in (0.8, 0.62, 0.5):
                w = tempo(base, len(base) / 16000 / 5 / pace)
                for db, name in ((-20, 'normal'), (-7, 'loud')):
                    m.add(f'pace-{pace}-{name}', m.pad(level(w, db)), t, 5)
