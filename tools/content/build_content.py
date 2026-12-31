"""Builds the bundled Quran and adhkar files from their published sources, and checks them.

  Quran: Tanzil Project (https://tanzil.net), CC BY 3.0, text copied verbatim,
         taken from https://github.com/risan/quran-json (data/tanzil).
  Adhkar: https://github.com/asellam/HisnElMuslim (MIT), a hand-checked transcription of
         "Hisn al-Muslim" by Sa'id al-Qahtani, with the book's own references.

Usage: build_content.py <quran-json clone> <HisnElMuslim clone> [<second adhkar source json>]
"""
import json, os, re, sys, difflib
q, h = sys.argv[1:3]
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../app/src/main/assets')
t = f'{q}/data/tanzil/'
uth = json.load(open(t + 'uthmani.json')); clean = json.load(open(t + 'simple-clean.json')); chapters = json.load(open(t + 'chapters.json'))['chapters']
total = 0
with open(f'{root}/quran/uthmani.txt', 'w') as a, open(f'{root}/quran/simple.txt', 'w') as b:
    for c in chapters:
        u, s = uth[str(c['id'])], clean[str(c['id'])]
        assert len(u) == len(s) == c['total_verses'], c
        for x, y in zip(u, s):
            assert x['verse'] == y['verse'] and '\n' not in x['text'] and '|' not in x['text']
            a.write(f"{c['id']}|{x['verse']}|{x['text']}\n"); b.write(y['text'] + '\n'); total += 1
assert total == 6236
with open(f'{root}/quran/surahs.txt', 'w') as f:
    for c in chapters: f.write(f"{c['id']}|{c['name']}|{'مكية' if c['type'] == 'meccan' else 'مدنية'}|{c['total_verses']}\n")

GROUPS = [
 ('morning', 'أذكار الصباح', [26]), ('evening', 'أذكار المساء', [27]), ('sleep', 'أذكار النوم', [28, 29, 30, 31]),
 ('waking', 'أذكار الاستيقاظ', [0]), ('after_prayer', 'أذكار ما بعد الصلاة', [24]), ('wudu', 'أذكار الوضوء', [7, 8]),
 ('adhan', 'أذكار الأذان', [14]), ('mosque', 'دخول المسجد والخروج منه', [11, 12, 13]), ('home', 'دخول المنزل والخروج منه', [10, 9]),
 ('toilet', 'دخول الخلاء والخروج منه', [5, 6]), ('food', 'الطعام والشراب والصيام', list(range(68, 77))), ('clothes', 'أذكار اللباس', [1, 2, 3, 4]),
 ('travel', 'السفر والركوب', list(range(95, 106))), ('weather', 'المطر والرياح والرعد', list(range(61, 68))),
 ('distress', 'الهم والحزن والكرب', [34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 45, 46]), ('illness', 'المرض والشفاء', [49, 50, 51, 124, 125]),
 ('repentance', 'الاستغفار والتوبة', [129, 44]), ('tasbih', 'التسبيح والتحميد والتهليل', [130, 131]),
 ('salawat', 'الصلاة على النبي ﷺ', [107]), ('prayer', 'أذكار الصلاة والدعاء فيها', [15, 16, 17, 18, 19, 20, 21, 22, 23, 32, 33, 25]),
 ('hajj', 'الحج والعمرة', list(range(115, 122))), ('family', 'الزواج والمولود', [79, 80, 81, 47, 48]),
 ('funeral', 'المصيبة والجنائز', list(range(52, 61))),
]
used = {i for _, _, ids in GROUPS for i in ids}
GROUPS.append(('life', 'آداب ومناسبات أخرى', [i for i in range(133) if i not in used]))
assert sorted(i for _, _, ids in GROUPS for i in ids) == list(range(133))
book = list(json.load(open(f'{h}/hisn.json')).items())
assert len(book) == 133

def tidy(s):
    s = s.replace('ـ', '').replace('\r', '')
    s = re.sub(r'\{', '﴿', s); s = re.sub(r'\}', '﴾', s)
    s = re.sub(r' +', ' ', s); s = re.sub(r' *\n *', '\n', s).strip()
    if s.startswith('(') and s.endswith(')') and s.count('(') == 1: s = s[1:-1].strip()
    return s

fold = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ى': 'ي', 'ة': 'ه', 'ؤ': 'و', 'ئ': 'ي'})
def letters(s): return re.sub('[^ءابتثجحخدذرزسشصضطظعغفقكلمنهوي]', '', s.translate(fold)).replace('ء', '')
quran = letters(''.join(y['text'] for c in chapters for y in clean[str(c['id'])]))
out, quotes, bad = [], 0, []
for key, title, ids in GROUPS:
    subs = []
    for i in ids:
        name, body = book[i]; items = []
        for n, x in enumerate(body['Adhkar']):
            text = tidy(x['Text']); ref = tidy(x['Reference'])
            for part in re.findall('﴿(.*?)﴾', text, re.S):
                for piece in re.split(r'\*|\(\d+\)|\.\.\.|…|﴿|[\d٠-٩]+', part):
                    p = letters(piece)
                    if len(p) > 6:
                        quotes += 1
                        if p not in quran and p.replace('ا', '') not in quran.replace('ا', ''): bad.append((i, piece.strip()[:90]))
            items.append({'id': f'{i}-{n}', 'text': text, 'count': max(1, int(x['Count'])), 'ref': ref})
        subs.append({'title': tidy(name), 'items': items})
    out.append({'key': key, 'title': title, 'chapters': subs})
json.dump(out, open(f'{root}/adhkar/adhkar.json', 'w'), ensure_ascii=False, separators=(',', ':'))
n = sum(len(s['items']) for g in out for s in g['chapters'])
print(f'{total} verses, {len(out)} groups, {n} adhkar, {quotes} Quran quotes checked, {len(bad)} not matched')
for b in bad: print('  check:', b)
if len(sys.argv) > 3:
    other = [letters(x['text']) for c in json.load(open(sys.argv[3])) for x in c['array']]
    low = 0
    for g in out:
        for s in g['chapters']:
            for x in s['items']:
                a = letters(x['text'])
                best = max(difflib.SequenceMatcher(None, a, o, autojunk=False).ratio() if abs(len(a) - len(o)) < 0.6 * max(len(a), len(o)) else 0 for o in other)
                if best < 0.9: low += 1; print(f'  differs {best:.2f} {x["id"]}: {x["text"][:110]!r}')
    print(low, 'items differ noticeably from the second source')
