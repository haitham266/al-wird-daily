"""Checks that the recordings each reciter needs really exist on their servers."""
import re, sys, urllib.request, urllib.error
from concurrent.futures import ThreadPoolExecutor
src = open('app/src/main/kotlin/org/alwird/daily/recitation/Reciters.kt').read()
counts = [int(l.split('|')[3]) for l in open('app/src/main/assets/quran/surahs.txt') if l.strip()]
urls = []
for id_, base, by_ayah in re.findall(r'Reciter\("(\w+)", "[^"]+", ((?:AYAH \+ )?"[^"]*"), (true|false)', src):
    if base == '""': continue
    base = base.replace('AYAH + ', '').strip('"')
    if by_ayah == 'true':
        # First, middle and last ayah of every surah.
        for s, n in enumerate(counts, 1): urls += [(id_, f'https://everyayah.com/data/{base}{s:03d}{a:03d}.mp3') for a in sorted({1, (n + 1) // 2, n})]
    else:
        only = {'shukri': [1, *range(41, 115)], 'suhaim': [1, 18, 19, 31, 49, 50, 51, 55, 56, 66, 67, 72, 75, 87, 89, 112]}.get(id_, range(1, 115))
        urls += [(id_, f'{base}{s:03d}.mp3') for s in only]
def ok(x):
    for _ in range(3):
        try:
            r = urllib.request.urlopen(urllib.request.Request(x[1], method='HEAD', headers={'User-Agent': 'al-wird-daily link check'}), timeout=25)
            return r.status == 200 and int(r.headers.get('Content-Length') or 1) > 0, ''
        except urllib.error.HTTPError as e:
            if e.code in (403, 404): return False, e.code
            why = e.code
        except Exception as e: why = type(e).__name__
    return False, why
with ThreadPoolExecutor(8) as p: res = list(p.map(ok, urls))
bad = [(u, w) for u, (good, w) in zip(urls, res) if not good]
for id_ in dict.fromkeys(u[0] for u in urls): print('AUDIO', id_, 'checked', sum(u[0] == id_ for u in urls), 'missing', sum(u[0][0] == id_ for u in bad))
for u, w in bad[:60]: print('AUDIO missing', u[1], w)
sys.exit(bool(bad))
