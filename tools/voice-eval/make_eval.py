"""Builds the voice evaluation set: synthetic voices, real recordings, noise and echo.

Usage: make_eval.py <work dir with voices/, lib/, human/> <output dir>
"""
import glob, json, os, re, subprocess, sys
import numpy as np, sherpa_onnx
work, out = sys.argv[1:3]
os.makedirs(out, exist_ok=True)
rng = np.random.default_rng(7)
rows = []
ONLY_FAST = os.environ.get('ONLY_FAST') == '1'
TARGETS = {
    'سبحان الله': 'سُبْحَانَ اللَّهِ', 'الحمد لله': 'الْحَمْدُ لِلَّهِ', 'الله أكبر': 'اللَّهُ أَكْبَرُ',
    'لا إله إلا الله': 'لَا إِلَهَ إِلَّا اللَّهُ', 'أستغفر الله': 'أَسْتَغْفِرُ اللَّهَ',
    'سبحان الله وبحمده': 'سُبْحَانَ اللَّهِ وَبِحَمْدِهِ', 'سبحان الله العظيم': 'سُبْحَانَ اللَّهِ الْعَظِيمِ',
    'لا حول ولا قوة إلا بالله': 'لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ',
    'اللهم صل على محمد': 'اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ',
    'حسبنا الله ونعم الوكيل': 'حَسْبُنَا اللَّهُ وَنِعْمَ الْوَكِيلُ',
}

def resample(w, sr):
    p = subprocess.run(['ffmpeg', '-v', 'error', '-f', 'f32le', '-ar', str(sr), '-ac', '1', '-i', '-', '-ar', '16000', '-f', 'f32le', '-'],
                       input=np.asarray(w, np.float32).tobytes(), capture_output=True, check=True)
    return np.frombuffer(p.stdout, np.float32).copy()

def load(f, *filters):
    af = ['-af', ','.join(filters)] if filters else []
    p = subprocess.run(['ffmpeg', '-v', 'error', '-i', f, *af, '-ar', '16000', '-ac', '1', '-f', 'f32le', '-'], capture_output=True)
    return np.frombuffer(p.stdout, np.float32).copy()

def trim(w):
    e = np.abs(w) > 0.02 * np.abs(w).max()
    i = np.flatnonzero(e)
    return w[max(0, i[0] - 160): i[-1] + 480]

def pad(w, before=0.5, after=0.6):
    return np.concatenate([np.zeros(int(before * 16000), np.float32), w, np.zeros(int(after * 16000), np.float32)])

def noise(w, snr):
    n = rng.normal(size=len(w) + 64).astype(np.float32)
    n = np.convolve(n, np.ones(8) / 8, 'same')[:len(w)]  # softer than white noise, like a fan
    active = w[np.abs(w) > 0.01]
    return (w + n * np.sqrt((active ** 2).mean() / (n ** 2).mean()) * 10 ** (-snr / 20)).astype(np.float32)

def echo(w):
    ir = np.zeros(4800); ir[0] = 1
    ir[400:] += rng.normal(size=4400) * np.exp(-np.arange(4400) / 1300) * 0.06
    return np.convolve(w, ir)[:len(w)].astype(np.float32)

def add(group, w, target, n):
    name = f'{len(rows):04d}.f32'
    np.asarray(w, np.float32).tofile(os.path.join(out, name))
    rows.append(f'{group}\t{name}\t{target}\t{n}')

voices = {}
for d in sorted(glob.glob(f'{work}/voices/vits-piper-*')):
    m = glob.glob(d + '/*.onnx')[0]
    voices[os.path.basename(d)] = sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
        vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=m, tokens=d + '/tokens.txt', data_dir=d + '/espeak-ng-data'), num_threads=2)))

def say(tts, text, speed=1.0):
    a = tts.generate(text, sid=0, speed=speed)
    return resample(a.samples, a.sample_rate)

singles = {}
for v, tts in ({} if ONLY_FAST else voices).items():
    for t, spoken in TARGETS.items():
        for speed, label in ((1.0, 'normal'), (1.5, 'fast'), (1.9, 'very-fast')):
            w = say(tts, ' '.join([spoken] * 6), speed)
            add(f'continuous-{label}', pad(w), t, 6)
            if label == 'fast':
                add('noise-10dB', noise(pad(w), 10), t, 6)
                add('echo', echo(pad(w)), t, 6)
                add('quiet-voice', pad(w) * 0.03 + rng.normal(size=len(pad(w))) * 2e-4, t, 6)
        one = trim(say(tts, spoken + '.', 1.2)); singles[(v, t)] = one
        add('spaced', pad(np.concatenate([np.concatenate([one, np.zeros(int(16000 * rng.uniform(.2, 1.5)), np.float32)]) for _ in range(6)])), t, 6)
        add('no-gap', pad(np.concatenate([one] * 6)), t, 6)
        half = one[: int(len(one) * 0.45)]
        add('neg-incomplete', pad(np.concatenate([np.concatenate([half, np.zeros(16000, np.float32)]) for _ in range(5)])), t, 0)
    # Similar phrases must not leak into each other.
    for spoken, t in (('سبحان الله وبحمده', 'سبحان الله'), ('سبحان الله العظيم', 'سبحان الله'), ('سبحان الله', 'سبحان الله وبحمده'),
                      ('الحمد لله', 'سبحان الله'), ('الله أكبر', 'سبحان الله'), ('أستغفر الله', 'سبحان الله'), ('لا إله إلا الله', 'الله أكبر'),
                      ('سبحان الله', 'أستغفر الله'), ('الحمد لله', 'لا إله إلا الله')):
        add('neg-other-dhikr', pad(say(tts, ' '.join([TARGETS[spoken]] * 5), 1.3)), t, 0)

# A second, independent voice (Saudi male), joined with no silence at all.
lib = {'01-subhanallah': 'سبحان الله', '02-alhamdulillah': 'الحمد لله', '03-allahu-akbar': 'الله أكبر', '19-la-ilaha-illallah': 'لا إله إلا الله',
       '08-hasbunallahu-wa-nimal-wakeel': 'حسبنا الله ونعم الوكيل', '07-la-hawla-wa-la-quwwata-illa-billah': 'لا حول ولا قوة إلا بالله',
       '23-subhanallahil-adheem': 'سبحان الله العظيم'}
for f, t in ({} if ONLY_FAST else lib).items():
    for tempo in (1.0, 1.5, 2.0):
        one = trim(load(f'{work}/lib/audio/tasbih/{f}.mp3', f'atempo={tempo}'))
        add(f'saudi-voice-x{tempo}', pad(np.concatenate([one] * 8)), t, 8)

# Real human recordings of adhkar; expected counts come from the published text.
strip = lambda s: re.sub('[^ء-ي ]', '', re.sub('[ً-ْٰـ]', '', s)).replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
for c in ([] if ONLY_FAST else json.load(open(f'{work}/human/adhkar.json'))):
    for item in c['array']:
        text = strip(item['text']); f = f"{work}/human{item['audio']}"
        if not os.path.exists(f): continue
        w = None
        for t in ('سبحان الله', 'أستغفر الله', 'الله أكبر', 'لا حول ولا قوة إلا بالله'):
            if strip(t) not in text and rng.random() < 0.12 and 'مره' not in text:
                w = load(f) if w is None else w
                if 16000 < len(w) < 16000 * 40: add('neg-human-speech', w, t, 0)

for f in ([] if ONLY_FAST else sorted(glob.glob(f'{work}/lib/audio/hadith/*.mp3'))[:30]):
    add('neg-ordinary-speech', load(f)[:16000 * 30], 'أستغفر الله', 0)
for f in ([] if ONLY_FAST else glob.glob('app/src/main/res/raw/*.wav')):
    for t in list(TARGETS)[:5]: add('neg-app-sounds', pad(np.tile(load(f), 3)), t, 0)
add('neg-noise', rng.normal(size=16000 * 60) * 0.05, 'الله أكبر', 0)

sys.modules.setdefault('make_eval', sys.modules['__main__'])
import make_fast; make_fast.build()
open(f'{out}/manifest.tsv', 'w').write('\n'.join(rows) + '\n')
here = os.path.dirname(os.path.abspath(__file__))
open(f'{out}/phrases.txt', 'w').write(open(f'{here}/phrases.txt').read())
print(len(rows), 'clips')
