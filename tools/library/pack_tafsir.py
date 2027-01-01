"""Checks every tafsir against the 6236 ayahs of the mushaf and packs the ones shipped inside the app.

Usage: pack_tafsir.py <tafsir_api/tafsir dir> <commit> <app assets dir>

Writes assets/tafsir/index.tsv (slug, title, author, death AH, ayahs covered, KB compressed, last surah, note, bundled)
and assets/tafsir/<slug>/<surah>.bin: gzip of lines "from|to|text" where consecutive ayahs with one text form one range.
"""
import gzip, json, os, re, sys, zlib
src, commit, assets = sys.argv[1:4]
# slug, title, author, year of death AH, last surah used, note, bundled
T = [
 ('ar-tafsir-muyassar', 'التفسير الميسّر', 'نخبة من العلماء، مجمع الملك فهد لطباعة المصحف الشريف', '', 114, 'الناشر: مجمع الملك فهد، عبر موسوعة القرآن الكريم QuranEnc.com', 'b'),
 ('ar-tafsir-al-mukhtasar', 'المختصر في تفسير القرآن الكريم', 'مركز تفسير للدراسات القرآنية', '', 114, 'الناشر: مركز تفسير، عبر موسوعة القرآن الكريم QuranEnc.com', 'b'),
 ('ar-tafsir-al-jalalayn', 'تفسير الجلالين', 'جلال الدين المحلي وجلال الدين السيوطي', '911', 114, '', 'b'),
 ('ar-tafsir-ibn-kathir', 'تفسير القرآن العظيم', 'ابن كثير', '774', 114, '', 'b'),
 ('ar-tafsir-al-tabari', 'جامع البيان', 'ابن جرير الطبري', '310', 114, '', ''),
 ('ar-tafsir-as-saadi', 'تيسير الكريم الرحمن', 'عبد الرحمن السعدي', '1376', 114, '', ''),
 ('ar-tafseer-al-qurtubi', 'الجامع لأحكام القرآن', 'القرطبي', '671', 114, '', ''),
 ('ar-tafsir-al-baghawi', 'معالم التنزيل', 'البغوي', '516', 114, '', ''),
 ('fath-al-qadir-al-shawkani', 'فتح القدير', 'الشوكاني', '1250', 114, '', ''),
 ('tafsir-al-razi', 'مفاتيح الغيب (التفسير الكبير)', 'فخر الدين الرازي', '606', 114, '', ''),
 ('ar-tafseer-tahrir-al-tanwir', 'التحرير والتنوير', 'محمد الطاهر ابن عاشور', '1393', 114, '', ''),
 ('adwa-al-bayan', 'أضواء البيان', 'محمد الأمين الشنقيطي', '1393', 58, 'ما كتبه الشيخ بنفسه، إلى آخر سورة المجادلة', ''),
 ('al-kashshaf-al-zamakhshari', 'الكشاف', 'الزمخشري', '538', 114, '', ''),
 ('al-muharrar-al-wajiz-ibn-atiyyah', 'المحرر الوجيز', 'ابن عطية الأندلسي', '542', 114, '', ''),
 ('tafsir-ibn-al-jawzi', 'زاد المسير', 'ابن الجوزي', '597', 114, '', ''),
 ('tafsir-al-baydawi', 'أنوار التنزيل', 'البيضاوي', '685', 37, 'المتاح إلى أثناء سورة الصافات', ''),
 ('tafsir-al-nasafi', 'مدارك التنزيل', 'النسفي', '710', 114, '', ''),
 ('ar-tafsir-al-khazin', 'لباب التأويل', 'الخازن', '741', 114, '', ''),
 ('tafsir-ibn-juzay', 'التسهيل لعلوم التنزيل', 'ابن جزي الكلبي', '741', 114, '', ''),
 ('al-bahr-al-muhit', 'البحر المحيط', 'أبو حيان الأندلسي', '745', 114, '', ''),
 ('al-lubab-fi-ulum-al-kitab', 'اللباب في علوم الكتاب', 'ابن عادل الحنبلي', '775', 114, '', ''),
 ('ar-tafsir-al-tha-alibi', 'الكشف والبيان', 'أبو إسحاق الثعلبي', '427', 114, '', ''),
 ('nazam-al-durar-al-biqa-i', 'نظم الدرر', 'البقاعي', '885', 114, '', ''),
 ('al-durr-al-manthur', 'الدر المنثور', 'السيوطي', '911', 114, '', ''),
 ('ar-tafsir-al-ulaymi', 'فتح الرحمن في تفسير القرآن', 'مجير الدين العليمي', '928', 114, '', ''),
 ('ar-tafsir-al-shirbini', 'السراج المنير', 'الخطيب الشربيني', '977', 114, '', ''),
 ('tafsir-abi-al-su-ood', 'إرشاد العقل السليم', 'أبو السعود', '982', 114, '', ''),
 ('jamia-al-bayan-aliji', 'جامع البيان', 'معين الدين الإيجي', '905', 114, '', ''),
 ('ar-tafsir-ruh-al-bayan', 'روح البيان', 'إسماعيل حقي', '1127', 114, '', ''),
 ('ar-tafsir-al-sawi', 'حاشية الصاوي على الجلالين', 'أحمد الصاوي', '1241', 114, '', ''),
 ('tafsir-al-alusi', 'روح المعاني', 'الآلوسي', '1270', 114, '', ''),
 ('fath-al-bayan-li-al-qanuji', 'فتح البيان في مقاصد القرآن', 'صديق حسن خان القنوجي', '1307', 114, '', ''),
 ('ar-tafsir-marah-labid', 'مراح لبيد', 'محمد نووي الجاوي', '1316', 114, '', ''),
 ('mahasin-al-ta-wil-al-qasimi', 'محاسن التأويل', 'جمال الدين القاسمي', '1332', 114, '', ''),
 ('tafsir-ibn-abi-hatim', 'تفسير القرآن العظيم مسنداً', 'ابن أبي حاتم الرازي', '327', 114, '', ''),
 ('tafsir-al-samarqandi', 'بحر العلوم', 'أبو الليث السمرقندي', '373', 114, '', ''),
 ('tafsir-ibn-abi-zamanin', 'تفسير القرآن العزيز', 'ابن أبي زمنين', '399', 114, '', ''),
 ('tafsir-makhi', 'الهداية إلى بلوغ النهاية', 'مكي بن أبي طالب', '437', 114, '', ''),
 ('tafsir-al-mawardi', 'النكت والعيون', 'الماوردي', '450', 114, '', ''),
 ('al-wajiz-wahidi', 'الوجيز', 'الواحدي', '468', 114, '', ''),
 ('tafsir-al-sam-ani', 'تفسير القرآن', 'أبو المظفر السمعاني', '489', 114, '', ''),
 ('ar-tafsir-ibn-abd-al-salam', 'تفسير العز بن عبد السلام', 'العز بن عبد السلام', '660', 114, '', ''),
 ('tafsir-ibn-al-qayyim', 'تفسير ابن القيم', 'ابن قيم الجوزية، مجموع من كتبه', '751', 114, '', ''),
 ('ar-ahkam-al-quran-ibn-al-arabi', 'أحكام القرآن', 'أبو بكر ابن العربي', '543', 114, 'آيات الأحكام', ''),
 ('ar-asbab-al-nuzul-al-wahidi', 'أسباب النزول', 'الواحدي', '468', 114, 'الآيات التي ورد في نزولها سبب', ''),
 ('ar-gharib-al-quran-ibn-qutayba', 'غريب القرآن', 'ابن قتيبة', '276', 114, 'الألفاظ الغريبة', ''),
]
count, words = {}, {}
bare = lambda s: re.sub('[^ء-ي ]', '', re.sub('[أإآٱ]', 'ا', s))
for l, plain in zip(open(f'{assets}/quran/uthmani.txt', encoding='utf8'), open(f'{assets}/quran/simple.txt', encoding='utf8'), strict=True):
    n, a = map(int, l.split('|')[:2]); count[n] = a; words[n, a] = bare(plain).split()
assert sum(count.values()) == 6236
os.makedirs(f'{assets}/tafsir', exist_ok=True)
rows = []
for slug, title, author, died, last, note, bundled in T:
    have = raw = quoted = tested = size = 0; lines = []
    for s in range(1, last + 1):
        b = open(f'{src}/{slug}/{s}.json', 'rb').read(); raw += len(zlib.compress(b, 6))
        t = {}
        for x in json.loads(b):
            assert x['surah'] == s and 1 <= x['ayah'] <= count[s] and x['ayah'] not in t, (slug, s, x['ayah'])
            t[x['ayah']] = (x['text'] or '').strip()
        have += sum(1 for v in t.values() if v)
        a = 1; per = []
        while a <= count[s]:
            z = a; text = t.get(a, '')
            while text and z < count[s] and t.get(z + 1, '') == text: z += 1
            if text:
                if bundled: per.append(f'{a}|{z}|' + text.replace('\n', '\u2028'))
                assert '\u2028' not in text
                lines.append(f'{s}|{a}|{z}|' + text.replace('\n', '\u2028'))
                # The commentary on a range quotes words of its ayahs: proof that the numbering is not shifted.
                w = {x for n in range(a, z + 1) for x in words[s, n] if len(x) > 3}
                if len(w) >= 3: tested += 1; c = set(bare(text).split()); quoted += len(w & c) * 3 >= len(w)
            a = z + 1
        if bundled:
            os.makedirs(f'{assets}/tafsir/{slug}', exist_ok=True)
            b = gzip.compress('\n'.join(per).encode(), 9, mtime=0); size += len(b)
            with open(f'{assets}/tafsir/{slug}/{s}.bin', 'wb') as f: f.write(b)
    print(f'{slug:36} ayahs {have:5} ranges {len(lines):5} quotes its ayah {quoted / max(tested, 1):.0%}', f'{size // 1024} KB bundled' if bundled else '')
    rows.append('\t'.join(map(str, (slug, title, author, died, have, raw // 1024, last, note, bundled))))
open(f'{assets}/tafsir/index.tsv', 'w', encoding='utf8').write('\n'.join(rows) + '\n')
json.dump({'commit': commit}, open(f'{assets}/tafsir/source.json', 'w'))
