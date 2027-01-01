"""Downloads every version of the featured books and keeps the one with the best table of contents.

Usage: pick_versions.py <metadata.tsv> <commit> <cache dir>   (rewrites column 6 of featured.tsv)
"""
import csv, gzip, os, re, sys, urllib.request
csv.field_size_limit(10 ** 9)
meta, commit, cache = sys.argv[1:4]
os.makedirs(cache, exist_ok=True)
here = os.path.dirname(os.path.abspath(__file__))
V = {}
for x in csv.DictReader(open(meta, encoding='utf8'), delimiter='\t'):
    if x['language'] == 'ara' and x['uncorrected_OCR'] == 'False': V.setdefault(x['book'], []).append(x)
out = []
for line in open(f'{here}/featured.tsv', encoding='utf8'):
    f = line.rstrip('\n').split('\t')[:5]
    vs = V.get(f[0], [])
    if not vs: print('NOT FOUND', f[0]); continue
    main = next((v for v in vs if v['status'] == 'pri'), vs[0]); size = int(main['char_length'])
    best = None
    for v in vs:
        if not (0.85 < int(v['char_length']) / size < 1.2) and v is not main: continue
        p = os.path.join(cache, os.path.basename(v['local_path']) + '.gz')
        if not os.path.exists(p):
            q = urllib.request.Request(f"https://raw.githubusercontent.com/OpenITI/RELEASE/{commit}/{v['local_path']}", headers={'Accept-Encoding': 'gzip'})
            try: r = urllib.request.urlopen(q, timeout=120); b = r.read()
            except Exception as e: print('   failed', v['version_uri'], e); continue
            open(p, 'wb').write(b if r.headers.get('Content-Encoding') == 'gzip' else gzip.compress(b))
        t = gzip.open(p, 'rt', encoding='utf8').read()
        body = t[t.find('#META#Header#End#'):]
        heads = len(re.findall(r'^### [|$]', body, re.M)) + len(re.findall(r'^# \|', body, re.M))
        # Work of modern editors (introductions, footnotes) and leftovers of web pages are not the author's text.
        front = body[:6000]; editor = len(re.findall('الناشر|تحقيق|المحقق|حقوق الطبع|الطبعة', front)); notes = body.count('_____'); web = len(re.findall('<[a-z/]|NOTMATCH', body))
        score = min(heads, 300) + (60 if 'Shamela' in v['id'] else 0) + (20 if v is main else 0) - 25 * min(editor, 8) - min(notes, 200) - min(web, 300)
        marks = f'editor={editor} notes={notes} web={web}'
        if best is None or score > best[0]: best = (score, v, heads, marks, os.path.getsize(p), len(t))
    _, v, heads, marks, gz, n = best
    print(f"{f[1][:38]:38} {v['id']:22} heads={heads} {marks} gz={gz // 1024}KB {f[4]}  of {len(vs)}")
    out.append('\t'.join(f + [v['local_path'].removeprefix('data/')]))
open(f'{here}/featured.tsv', 'w', encoding='utf8').write('\n'.join(out) + '\n')
