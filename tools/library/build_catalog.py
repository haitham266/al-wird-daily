"""Builds the library catalogue from the OpenITI corpus metadata.

  OpenITI corpus (https://github.com/OpenITI/RELEASE), release 2025.1.9, CC BY-NC-SA 4.0.
  Only authors who died in or before 1340 AH (1922 CE) are listed, so the works themselves are
  out of copyright. Uncorrected OCR, poetry collections and worldly subjects are left out.

Usage: build_catalog.py <OpenITI_metadata.tsv> <commit of OpenITI/RELEASE> <output dir>
"""
import collections, csv, html, json, re, sys
csv.field_size_limit(10 ** 9)
meta, commit, out = sys.argv[1:4]
LAST_DEATH = 1340

SECTIONS = [
    ('quran', 'القرآن الكريم وعلومه'), ('tafsir', 'التفسير وأسباب النزول'), ('tajwid', 'التجويد والقراءات'),
    ('aqida', 'العقيدة والتوحيد وأصول الدين'), ('names', 'أسماء الله الحسنى'), ('hadith', 'الحديث النبوي'),
    ('sharh', 'شروح الحديث'), ('mustalah', 'علوم الحديث ومصطلحه'), ('fiqh', 'الفقه العام والمقارن'),
    ('hanafi', 'الفقه الحنفي'), ('maliki', 'الفقه المالكي'), ('shafii', 'الفقه الشافعي'), ('hanbali', 'الفقه الحنبلي'),
    ('schools', 'فقه المدارس الأخرى'), ('usul', 'أصول الفقه وقواعده'), ('fatawa', 'الفتاوى والأحكام'),
    ('faraid', 'المواريث والفرائض'), ('economy', 'الاقتصاد الإسلامي والسياسة الشرعية'), ('sira', 'السيرة النبوية والشمائل'),
    ('qisas', 'قصص الأنبياء والصحابة'), ('tarikh', 'التاريخ الإسلامي'), ('tarajim', 'تراجم العلماء والأعلام'),
    ('adhkar', 'الأذكار والأدعية والرقية'), ('akhlaq', 'الأخلاق والآداب والتربية'), ('tazkiya', 'تزكية النفس والتوبة'),
    ('raqaiq', 'الزهد والرقائق'), ('dawa', 'الدعوة والوعظ والخطب'), ('lugha', 'اللغة العربية والنحو والبلاغة'),
    ('general', 'الموسوعات والبحوث الإسلامية'),
]
norm = lambda s: re.sub('[ً-ْٰـ]', '', s).translate(str.maketrans('أإآٱىة', 'اااايه'))

def section(title, tags):
    t, g = norm(title), ' ' + ' '.join(tags) + ' '
    has = lambda *w: any(re.search(r'(^|\W)(ال|و|في |ب)?' + norm(x), t) for x in w)
    tag = lambda *w: any(x in g for x in w)
    if re.match(r'(شرح )?ديوان ', t) or has('شعر ', 'اشعار', 'قصيده', 'المعلقات', 'الاغاني') or ('_SHICR' in tags): return None
    if has('اسماء الله', 'الاسماء الحسني', 'المقصد الاسني'): return 'names'
    if has('اسباب النزول', 'اسباب نزول'): return 'tafsir'
    if re.match(r'(الجامع |الجمع |المستخرج |صحيح|سنن|مسند|السنن|المسند|موطا|الموطا|المستدرك|المعجم (الكبير|الاوسط|الصغير)|مصنف|المصنف)', t) and not has('شرح', 'حاشيه', 'فقه', 'البيان') and tag('حديث', 'الحديث', ' _HADITH ', ' _SAHIH ', ' _SUNAN '): return 'hadith'
    if has('تجويد', 'قراءات', 'القراء ', 'مخارج الحروف') or tag(' _TAJWID ', ' _QIRAAT '): return 'tajwid'
    if has('الفرائض', 'المواريث', 'الرحبيه', 'السراجيه') and not has('شعب'): return 'faraid'
    if has('الخراج', 'الاموال', 'الحسبه', 'الكسب', 'السياسه الشرعيه', 'الاحكام السلطانيه', 'البيوع', 'التجاره') : return 'economy'
    if has('الشمائل', 'شمائل', 'السيره', 'سيره النبي', 'مغازي', 'دلائل النبوه', 'الشفا بتعريف', 'المولد', 'زاد المعاد') or tag(' _SIRA ', ' _SHAMAIL ', ' _NABI ', 'السيرة والشمائل'): return 'sira'
    if has('قصص الانبياء', 'قصص', 'فضائل الصحابه', 'معرفه الصحابه', 'معجم الصحابه', 'اسد الغابه', 'الاصابه في', 'الاستيعاب في'): return 'qisas'
    if has('اذكار', 'الدعاء', 'ادعيه', 'عمل اليوم والليله', 'الرقيه', 'الكلم الطيب', 'الصلاه علي النبي', 'الطب النبوي') or tag(' _ADHKAR_ONLY '): return 'adhkar'
    if tag('التفاسير', ' _TAFSIR ', 'مصادر التفسير', 'التفسير'): return 'tafsir'
    if tag(' _QURAN ', 'علوم القرآن'): return 'quran'
    if has('شرح السنه للبربهاري'): return 'aqida'
    if tag('شروح الحديث', 'كتب الشروح') : return 'sharh'
    if tag('الغريب والمعاجم', 'المعاجم والغريب', ' _GHARIB ', ' _MACAJIM ') and not tag('المسانيد والمعاجم', 'التراجم', ' _TARAJIM '): return 'lugha'
    if has('علل', 'ضعفاء', 'الجرح والتعديل', 'المراسيل', 'مصطلح', 'تدريب الراوي', 'نخبه الفكر', 'علوم الحديث', 'المدلسين', 'المختلطين') or tag(' _CILAL ', ' _MUSTALAHAT ', 'علوم الحديث', 'مصطح الحديث', 'العلل والسؤالات', ' _SUALAT ', ' _DACIF ', ' _THIQAT ', ' _MAWDUC ', 'رجال الحديث', ' _TAKHRIJ '): return 'mustalah'
    if has('فتاوي', 'الفتاوي', 'مسائل الامام', 'اجوبه') or tag(' _FATAWA ', '@الفتاوى'): return 'fatawa'
    if tag('أصول الفقه', ' _USUL ', ' _QAWACID ', ' _USULIYYA '): return 'usul'
    if tag('فقه حنفي', 'الفقه الحنفي', ' _HANAFI '): return 'hanafi'
    if tag('فقه مالكي', 'الفقه المالكي', ' _MALIKI '): return 'maliki'
    if tag('فقه شافعي', 'الفقه الشافعي', ' _SHAFICI '): return 'shafii'
    if tag('فقه حنبلي', 'الفقه الحنبلي', ' _HANBALI '): return 'hanbali'
    if tag('الحديث السنية') and tag('متون الحديث', ' _SUNAN '): return 'hadith'
    if tag('فقه الشيعة', 'Zaydiyya@الفقه', 'ShamIbadiyya@فقه', 'ShamIbadiyya@الفقه'): return 'schools'
    if tag(' _FIQH ') and tag('_SHICI', 'Zaydiyya@', 'ShamIbadiyya@', 'الشيعية ـ قسم الفقه'): return 'schools'
    if tag('فقه عام', ' _FIQH ', 'كتب الفقه', 'مسائل فقهية', ' _QADA ', ' _AHKAM '): return 'fiqh'
    if tag('العقيدة', ' _CAQAID ', 'العقائد', 'التوحيد وأصول الدين', ' _MILAL ', ' _FIRAQ ', ' _IMAM ', ' _RUDUD ', 'عقدية'): return 'aqida'
    if has('الزهد', 'الرقه والبكاء', 'الموت', 'القبور', 'الورع', 'ذم الدنيا', 'صفه الصفوه', 'حليه الاولياء', 'المنامات', 'المحتضرين'): return 'raqaiq'
    if has('التوبه', 'محاسبه النفس', 'مدارج السالكين', 'احياء علوم', 'الفوائد لابن القيم', 'الداء والدواء', 'الصبر', 'الشكر', 'الاخلاص', 'قوت القلوب', 'القشيريه', 'اغاثه اللهفان', 'عيوب النفس', 'صيد الخاطر') or tag(' _SULUK ', ' _TAZKIYA ', ' _TASAWWUF ', 'التزكية'): return 'tazkiya'
    if has('خطب', 'المواعظ', 'الوعظ', 'التذكره', 'بحر الدموع', 'المدهش', 'النصيحه', 'نصيحه', 'الدعوه', 'الامر بالمعروف'): return 'dawa'
    if tag('الأجزاء الحديثية', 'متون الحديث', 'أجزاء حديثية', 'الحديث النبوي', ' _HADITH ', ' _AJZA ', 'المسانيد', 'الحديث الشيعية', 'الحديث السنية', 'Zaydiyya@الحديث', 'الأجزاء المسندة', 'الكتب المسندة'):
        if not tag('الرقاق والآداب', ' _AKHLAQ '): return 'hadith'
    if tag(' _RAQAIQ ', 'الرقاق') and not tag(' _AKHLAQ '): return 'raqaiq'
    if tag(' _AKHLAQ ', 'الأخلاق والسلوك', 'الرقاق والآداب'): return 'akhlaq'
    if tag('النحو والصرف', ' _NAHW ', ' _SARF ', 'الغريب والمعاجم', ' _MACAJIM ', ' _LUGHA ', 'المعاجم والغريب', 'البلاغة والفصاحة', 'علوم اللغة'): return 'lugha'
    if tag('التراجم', ' _TARAJIM ', ' _TABAQAT ', ' _WAFAYAT '): return 'tarajim'
    if tag('التاريخ', ' _TARIKH ', 'تواريخ', 'السير والتاريخ'): return 'tarikh'
    if tag(' _TARAIF '): return None
    if tag('بحوث ومسائل', 'كتب ابن تيمية', 'كتب ابن القيم', 'كتب السيوطي', 'الجوامع والمجلات', 'مباحث وردود', 'مجاميع أئمة'): return 'general'
    return None

def school(tags):
    g = ' ' + ' '.join(tags) + ' '
    if 'Zaydiyya@' in g: return 'زيدي'
    if 'ShamIbadiyya@' in g: return 'إباضي'
    if ' _TWELVERS ' in g or re.search('@[^@]*(الشيعية|الشيعة) ?(ـ|الإمامية|الى|من القرن)', g) or 'عند الشيعة' in g: return 'شيعي إمامي'
    for key, name in (('hanafis', 'حنفي'), ('malikis', 'مالكي'), ('shafiis', 'شافعي'), ('hanbalis', 'حنبلي')):
        if f'GAL@{key}' in g: return name
    for key, name in (('_HANAFI', 'حنفي'), ('_MALIKI', 'مالكي'), ('_SHAFICI', 'شافعي'), ('_HANBALI', 'حنبلي')):
        if f' {key} ' in g: return name
    return ''

def split(s):
    s = re.sub(r'(?<=\bال)¶\s*', '', html.unescape(s)).replace('¶', ' ')
    return [re.sub(r'[\s\u200e\u200f]+', ' ', x).strip() for x in s.split(' :: ') if x.strip()]
def good(s):
    s = re.sub(r'(?<=[ء-ي])c(?=[ء-ي])', 'ع', s)
    s = re.sub(r'\s+', ' ', re.sub(r'\s*[\[(][^\])]*[\])]\s*$', '', s)).strip(' -_.،')
    return re.sub(r'(\s+-\s*|\s+|،\s*)(ت|ط|تحقيق|المحقق|بتحقيق)([: ]\S.*|)$', '', s) if len(s) > 12 else s
RANK = {'.completed': 0, '.mARkdown': 1, '.inProgress': 3}
def quality(x):
    ext = next((v for k, v in RANK.items() if x['local_path'].endswith(k)), 4)
    src = next((i for i, p in enumerate(('Shamela', 'Sham19Y', 'JK', 'ShamAY', 'Sham', 'Zaydiyya', 'Shia')) if x['id'].startswith(p)), 9)
    return (ext, src)

groups = collections.defaultdict(list)
for x in csv.DictReader(open(meta, encoding='utf8'), delimiter='\t'):
    if x['language'] == 'ara' and x['uncorrected_OCR'] == 'False' and x['date'].isdigit() and int(x['date']) <= LAST_DEATH: groups[x['book']].append(x)
import os
here = os.path.dirname(os.path.abspath(__file__))
# The best known books: checked titles, authors, sections and editions; "b" marks those inside the app.
featured = {f[0]: (i + 1, f) for i, f in enumerate(l.rstrip('\n').split('\t') for l in open(f'{here}/featured.tsv', encoding='utf8'))}
rows = []
for uri, versions in groups.items():
    if uri.startswith('0001Quran'): continue  # the app has its own verified mushaf
    main = next((v for v in versions if v['status'] == 'pri'), versions[0])
    size = int(main['char_length'] or 0)
    near = [v for v in versions if size and 0.85 < int(v['char_length'] or 0) / size < 1.2 and not v['parts'].strip()]
    best = min(near or [main], key=quality)
    titles = [good(t) for v in (best, main, *versions) for t in split(v['title_ar'])]
    titles = [t for t in titles if len(t) > 2 and not re.search('[A-Za-z]', t)]
    authors = [a for v in (main, best, *versions) for a in split(v['author_ar']) if not re.match('تحقيق|المحقق|المؤلف', a)]
    if not titles or not authors or size < 800: continue
    tags = [t.replace('\t', ' ') for v in versions for t in split(v['tags'])]
    title = titles[0]; author = min(authors, key=lambda a: abs(len(a) - 22))
    key = section(title, tags)
    # Polemics that insult another school by name are left out, whichever side wrote them.
    if re.search('النواصب|الرافض|الروافض|الخاطئة|لرجم|زنادقة', title): continue
    if not key and uri not in featured: continue
    edition = ' - '.join(e for e in split(best['ed_info']) if not e.startswith('http'))[:160]
    row = [uri, title[:140], author[:80], str(int(main['date'])), key, school(tags), best['local_path'].removeprefix('data/'), best['char_length'], edition, '', '']
    if uri in featured:
        rank, f = featured[uri]
        v = next(v for v in versions if v['local_path'] == 'data/' + f[5])
        row[1], row[2], row[4], row[6], row[7] = f[1], f[3], f[2], f[5], v['char_length']
        row[8] = ' - '.join(e for e in split(v['ed_info']) if not e.startswith('http'))[:160]; row[9] = str(rank); row[10] = f[4]
    rows.append(row)
# One entry per title and author.
seen, final = set(), []
for r in sorted(rows, key=lambda r: (r[3].zfill(4), r[1])):
    k = (norm(r[1]), r[0].split('.')[0])
    if k in seen: continue
    seen.add(k); final.append([re.sub(r'[\t\n\r]', ' ', c).strip() for c in r])
with open(f'{out}/books.tsv', 'w', encoding='utf8') as f:
    for r in final: f.write('\t'.join(r) + '\n')
json.dump({'version': 1, 'count': len(final), 'base': f'https://raw.githubusercontent.com/OpenITI/RELEASE/{commit}/data/', 'source': 'OpenITI 2025.1.9', 'license': 'CC BY-NC-SA 4.0',
           'sections': [{'key': k, 'title': t} for k, t in SECTIONS]}, open(f'{out}/library.json', 'w', encoding='utf8'), ensure_ascii=False, indent=1)
c = collections.Counter(r[4] for r in final)
print(len(final), 'books by', len({r[0].split('.')[0] for r in final}), 'authors')
for k, t in SECTIONS: print(c[k], t, '::', ' | '.join(r[1][:32] for r in final if r[4] == k)[:230])
print(collections.Counter(r[5] for r in final))
