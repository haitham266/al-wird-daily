"""Ayah starts from muslimappuz/quran-word-timings (CC BY 4.0).  Usage: import_word_timings.py <clone dir> <app assets dir>

Writes assets/timings/<reciter>.txt, one line per surah: surah|end|start of ayah 1,start of ayah 2,... in milliseconds.
"""
import gzip, json, sys
src, assets = sys.argv[1:3]
counts = [int(l.split('|')[3]) for l in open(f'{assets}/quran/surahs.txt', encoding='utf8') if l.strip()]
for id_, file in (('yamani', 'Wadeea_Al_Yamani_mq219'), ('lahoni', 'Mustafa_Al_Lahoni_mq126')):
    spans = json.loads(gzip.open(f'{src}/data/{file}.json.gz').read())['~s']
    with open(f'{assets}/timings/{id_}.txt', 'w') as out:
        for s, n in enumerate(counts, 1):
            v = spans[str(s)]
            assert len(v) == n and all(a < b for (a, _), (b, _) in zip(v, v[1:])) and v[-1][1] > v[-1][0], (id_, s)
            out.write(f'{s}|{v[-1][1]}|{",".join(str(a) for a, _ in v)}\n')
