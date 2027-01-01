"""Checks that the sources of the books and tafsirs answer: every tafsir, and every seventh book."""
import json, sys, urllib.request, urllib.error
from concurrent.futures import ThreadPoolExecutor
A = 'app/src/main/assets'
head = json.load(open(f'{A}/library/library.json')); commit = json.load(open(f'{A}/tafsir/source.json'))['commit']
books = [l.split('\t') for l in open(f'{A}/library/books.tsv', encoding='utf8')]
urls = [('books', head['base'] + b[6]) for i, b in enumerate(books) if b[9] or i % 7 == 0]
for l in open(f'{A}/tafsir/index.tsv', encoding='utf8'):
    f = l.split('\t')
    for s in {1, 2, int(f[6])}:
        urls.append(('tafsir', f'https://raw.githubusercontent.com/spa5k/tafsir_api/{commit}/tafsir/{f[0]}/{s}.json'))
    urls.append(('tafsir mirror', f'https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@{commit}/tafsir/{f[0]}/1.json'))
def ok(x):
    for _ in range(3):
        try: return urllib.request.urlopen(urllib.request.Request(x[1], method='HEAD', headers={'User-Agent': 'al-wird-daily link check'}), timeout=25).status == 200
        except urllib.error.HTTPError as e:
            if e.code == 404: return False
        except OSError: pass
    return False
with ThreadPoolExecutor(8) as p: res = list(p.map(ok, urls))
for k in ('books', 'tafsir', 'tafsir mirror'): print('LIBRARY', k, 'checked', sum(u[0] == k for u in urls), 'missing', sum(u[0] == k and not r for u, r in zip(urls, res)))
bad = [u for u, r in zip(urls, res) if not r]
for u in bad[:40]: print('LIBRARY missing', u[1])
sys.exit(any(u[0] != 'tafsir mirror' for u in bad))
