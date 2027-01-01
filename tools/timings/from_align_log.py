"""Turns the output of AlignTest (workflow "align") into timings files.  Usage: from_align_log.py <log> <app assets dir> <reciter>..."""
import re, sys
log, assets, *who = sys.argv[1:]
counts = [int(l.split('|')[3]) for l in open(f'{assets}/quran/surahs.txt', encoding='utf8') if l.strip()]
LATE = 300  # the letters are heard about this long after the voice begins, measured on reciters with known timings
found = {w: {} for w in who}
for l in open(log, errors='ignore'):
    m = re.search(r'ALIGN (\w+)\|(\d+)\|(\d+)\|([\d,]+)\|', l)
    if m and m[1] in found: found[m[1]][int(m[2])] = (int(m[3]), [max(int(x) - LATE, 0) for x in m[4].split(',')])
for w, surahs in found.items():
    with open(f'{assets}/timings/{w}.txt', 'w') as out:
        for s, (end, v) in sorted(surahs.items()):
            assert len(v) == counts[s - 1] and all(a < b for a, b in zip(v, v[1:])) and end > v[-1], (w, s)
            out.write(f'{s}|{end}|{",".join(map(str, v))}\n')
    print(w, len(surahs), 'surahs', sum(len(v) for _, v in surahs.values()), 'ayahs')
