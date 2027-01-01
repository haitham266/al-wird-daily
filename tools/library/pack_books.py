"""Copies the catalogue and the books marked "b" in featured.tsv into the app.  Usage: pack_books.py <cache dir of pick_versions.py> <app assets dir>"""
import gzip, os, shutil, sys
cache, assets = sys.argv[1:3]
here = os.path.dirname(os.path.abspath(__file__)); out = f'{assets}/library'
shutil.rmtree(out, ignore_errors=True); os.makedirs(f'{out}/books')
for n in ('books.tsv', 'library.json'): shutil.copy(f'{here}/../../catalog/{n}', out)
total = n = 0
for line in open(f'{here}/featured.tsv', encoding='utf8'):
    f = line.rstrip('\n').split('\t')
    if f[4] != 'b': continue
    data = gzip.compress(gzip.open(f'{cache}/{os.path.basename(f[5])}.gz').read(), 9, mtime=0)
    open(f'{out}/books/{f[0]}.bin', 'wb').write(data); total += len(data); n += 1
print(n, 'books,', total // 1024, 'KB')
