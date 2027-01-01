package org.alwird.daily.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.alwird.daily.WirdApp
import org.alwird.daily.library.BookInfo
import org.alwird.daily.library.BookState
import org.alwird.daily.library.Catalog
import org.alwird.daily.library.DayReading
import org.alwird.daily.library.Fetch
import org.alwird.daily.library.Move
import org.alwird.daily.library.OwnBook
import org.alwird.daily.speech.BookScript
import org.alwird.daily.speech.PagesScript
import org.alwird.daily.wird
import java.io.IOException
import java.time.LocalDate

/** Each section has its own leather, so a shelf can be read at a glance. */
private val leathers = mapOf(
    "quran" to 0xFF0F4A3A, "tafsir" to 0xFF14563F, "tajwid" to 0xFF1E6650, "aqida" to 0xFF23365C, "names" to 0xFF2F4377, "hadith" to 0xFF6B2A22,
    "sharh" to 0xFF7C3A2A, "mustalah" to 0xFF5A3A33, "fiqh" to 0xFF3D4A1F, "hanafi" to 0xFF465524, "maliki" to 0xFF52602C, "shafii" to 0xFF3A5230,
    "hanbali" to 0xFF2F4A35, "schools" to 0xFF50543A, "usul" to 0xFF4B3E22, "fatawa" to 0xFF5B4A25, "faraid" to 0xFF54452E, "economy" to 0xFF3C4B48,
    "sira" to 0xFF7A5A1C, "qisas" to 0xFF8A6526, "tarikh" to 0xFF5E3F23, "tarajim" to 0xFF6A4A30, "adhkar" to 0xFF1F5A63, "akhlaq" to 0xFF2C6168,
    "tazkiya" to 0xFF4A3763, "raqaiq" to 0xFF57446E, "dawa" to 0xFF5C3550, "lugha" to 0xFF2E4A66, "general" to 0xFF3E4650, "own" to 0xFF55574A,
)

/** A drawn cover: coloured leather, a gold frame and the title in the middle. */
@Composable
fun Cover(title: String, author: String, section: String, width: Dp, modifier: Modifier = Modifier) {
    val base = Color(leathers[section] ?: 0xFF0F4A3A)
    Box(modifier.width(width).aspectRatio(.69f).clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 9.dp, bottomEnd = 9.dp)).background(Brush.horizontalGradient(listOf(base.copy(red = base.red * .7f, green = base.green * .7f, blue = base.blue * .7f), base, base)))) {
        StarLattice(Modifier.matchParentSize(), Gold.copy(alpha = .10f))
        Box(Modifier.fillMaxSize().padding(width * .06f).clip(RoundedCornerShape(5.dp)).background(Gold.copy(alpha = .75f)).padding(1.dp).clip(RoundedCornerShape(4.dp)).background(base.copy(alpha = .93f)))
        // The cover is a picture of a book: its letters follow its size and not the text setting.
        androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
            Column(Modifier.fillMaxSize().padding(width * .11f), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                Icon(Ico.Star, null, Modifier.size(width * .17f), tint = Gold)
                val size = width.value * when { title.length > 46 -> .088f; title.length > 26 -> .105f; title.length > 14 -> .125f; else -> .15f }
                Text(title, color = Ivory, fontFamily = Amiri, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.45f).sp, textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis)
                Text(author, color = Gold, fontFamily = Amiri, fontSize = (width.value * .083f).sp, lineHeight = (width.value * .13f).sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

fun hijriDeath(b: BookInfo) = if (b.died > 0) "ت ${b.died} هـ" else ""

/** Opens the book in the right reader: PDF pages stay pictures, everything else is text. */
fun readRoute(b: BookInfo) = if (b.path == "pdf") "pdf/${b.id}" else "read/${b.id}/-1"

/** Starts reading aloud from where the listener stopped. */
fun listen(app: WirdApp, b: BookInfo, context: Context, from: Int? = null) = app.scope.launch {
    val n = app.speaker.now.value
    if (n?.key == b.id && from == null) { if (!n.playing) app.speaker.resume(); return@launch }
    try {
        val at = from ?: app.shelf.dao.book(b.id)?.heard ?: 0
        if (b.path == "pdf") {
            val pages = pdfText(app, b)
            when {
                pages == null -> toast(context, "قراءة ملفات PDF بالصوت تحتاج أندرويد 15 أو أحدث. جرّب نسخة EPUB أو TXT من الكتاب.")
                pages.all { it.isBlank() } -> toast(context, "هذا الملف صور ممسوحة بلا نص، فلا يمكن قراءته بالصوت.")
                else -> app.speaker.play(PagesScript(app.shelf, b, pages), at)
            }
        } else app.speaker.play(BookScript(app.shelf, b, app.shelf.open(b.id)), at)
    } catch (e: IOException) { toast(context, "تعذر فتح الكتاب. أعد تنزيله ثم حاول مرة أخرى.") }
}

fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

@Composable
private fun rememberCatalog(): Catalog? { val app = LocalContext.current.wird; val c by app.shelf.catalog.collectAsState(); return c }

@Composable
fun BookRow(b: BookInfo, detail: String? = null, trailing: @Composable () -> Unit = {}, open: () -> Unit) = Panel(onClick = open) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Cover(b.title, b.author, b.section, 58.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Muted(listOf(b.author, hijriDeath(b), b.school).filter { it.isNotEmpty() }.joinToString("، ").local())
            if (detail != null) Text(detail.local(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        trailing()
    }
}

@Composable
private fun StateCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, s: BookState, part: Float, open: () -> Unit) = Panel(onClick = open) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Cover(s.title, s.author, s.section, 54.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary); Text(title, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary) }
            Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator({ part }, Modifier.fillMaxWidth(), drawStopIndicator = {})
            Muted("${percent(part)}٪".local())
        }
    }
}

fun percent(part: Float): String = (part * 100).let { if (it > 0f && it < 10f) "%.1f".format(java.util.Locale.US, it) else it.toInt().toString() }

/** On the home page, right under the wird. */
@Composable
fun LibraryCard(today: LocalDate, go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val catalog = rememberCatalog()
    val recent by remember { app.shelf.dao.recent() }.collectAsState(emptyList())
    val last = recent.firstOrNull()
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(EmeraldDeep).clickable(onClickLabel = "فتح المكتبة") { go("library") }.testTag("library-card")) {
        StarLattice(Modifier.matchParentSize(), Gold.copy(alpha = .10f))
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Gold.copy(alpha = .18f)), Alignment.Center) { Icon(Ico.Library, null, Modifier.size(26.dp), tint = Gold) }
                Column(Modifier.weight(1f)) {
                    Text("المكتبة الإسلامية", color = Ivory, style = MaterialTheme.typography.titleLarge)
                    Text((if (catalog == null) "قراءة واستماع مجاناً" else "${catalog.books.size} كتاب، قراءة واستماع مجاناً").local(), color = Ivory.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
                }
                Icon(Ico.Go, null, Modifier.size(20.dp), tint = Gold)
            }
            val day = catalog?.ofDay(today.toEpochDay())
            val title = last?.title ?: day?.title
            if (title != null) Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Ivory.copy(alpha = .08f)).clickable { if (last != null) go(if (last.section == "own") "book/${last.id}" else "read/${last.id}/-1") else if (day != null) go("book/${day.id}") }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Cover(title, last?.author ?: day!!.author, last?.section ?: day!!.section, 46.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (last != null) "تابع القراءة" else "كتاب اليوم", color = Gold, style = MaterialTheme.typography.labelLarge)
                    Text(title, color = Ivory, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (last != null) Text("${percent(last.percent)}٪".local(), color = Ivory.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val catalog = rememberCatalog()
    val recent by remember { app.shelf.dao.recent() }.collectAsState(emptyList())
    val heard by remember { app.shelf.dao.heard() }.collectAsState(emptyList())
    val days by remember { app.shelf.dao.days() }.collectAsState(emptyList())
    val today = LocalDate.now()
    Page("المكتبة الإسلامية", back, actions = { IconButton({ go("find") }) { Icon(Ico.Search, "البحث في المكتبة") } }) {
        val c = catalog
        if (c == null) { item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() } }; return@Page }
        recent.firstOrNull()?.let { s -> item(key = "read") { StateCard("متابعة القراءة", Ico.Book, s, s.percent) { go(if (s.section == "own") "book/${s.id}" else "read/${s.id}/-1") } } }
        heard.firstOrNull()?.let { s -> item(key = "heard") { val context = LocalContext.current; StateCard("متابعة الاستماع", Ico.Headphones, s, s.heardPercent) { app.scope.launch { app.shelf.info(s.id)?.let { if (app.shelf.here(it)) listen(app, it, context) else go("book/${it.id}") } } } } }
        c.ofDay(today.toEpochDay())?.let { b -> item(key = "day") { Panel(onClick = { go("book/${b.id}") }, color = MaterialTheme.colorScheme.tertiaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Cover(b.title, b.author, b.section, 72.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("كتاب اليوم", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary); Text(b.title, style = MaterialTheme.typography.titleLarge); Muted("${b.author}، ${hijriDeath(b)}".local()) }
            }
        } } }
        item { SectionTitle("كتب مشهورة") }
        item { LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(c.featured, key = { it.id }) { b -> Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "${b.title}، ${b.author}" }.clickable { go("book/${b.id}") }) { Cover(b.title, b.author, b.section, 104.dp) } } } }
        item { SectionTitle("مكتبتي") }
        item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((k, t) in listOf("favorites" to "المفضلة", "recent" to "قرأتها أخيراً", "here" to "على هاتفي", "own" to "ملفاتي")) FilterChip(false, { go("books/$k") }, { Text(t) })
            FilterChip(false, { go("tafsir-favorites") }, { Text("التفسير المحفوظ") })
        } }
        item { SectionTitle("الأقسام") }
        item { FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 2) {
            for (s in c.sections) Panel(Modifier.weight(1f), onClick = { go("books/${s.key}") }) {
                Box(Modifier.width(34.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(leathers[s.key] ?: 0xFF0F4A3A)))
                Text(s.title, style = MaterialTheme.typography.titleSmall, minLines = 2)
                Muted("${c.count(s.key)} كتاب".local())
            }
            if (c.sections.size % 2 == 1) Spacer(Modifier.weight(1f))
        } }
        item { NavRow(Ico.Book, "تفاسير القرآن", "${app.tafsir.all.size} تفسيراً مرتبة على الآيات".local()) { go("tafsirs") } }
        item { NavRow(Ico.Chart, "إحصائيات القراءة", minutes(days.firstOrNull { it.day == today.toString() }?.seconds ?: 0).let { "قرأت اليوم $it" }.local()) { go("reading-stats") } }
        item { NavRow(Ico.Headphones, "القراءة الصوتية", "الصوت والسرعة ومحرك النطق") { go("speech") } }
        item { NavRow(Ico.Download, "التخزين وتحديث الفهرس", "حجم الكتب المحفوظة") { go("storage") } }
        item { Muted("${c.books.size} كتاباً لنحو ${c.authors} مؤلفاً ممن توفوا قبل أكثر من مئة عام هجري، بنصوصها الكاملة كما نشرتها مدونة OpenITI المفتوحة.".local()) }
    }
}

/** A section, or one of the reader's own lists. */
@Composable
fun BooksScreen(key: String, go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val c = rememberCatalog()
    val version by app.shelf.version.collectAsState()
    val transfers by app.shelf.transfers.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val title = when (key) { "favorites" -> "المفضلة"; "recent" -> "قرأتها أخيراً"; "here" -> "على هاتفي"; "own" -> "ملفاتي"; else -> c?.sections?.firstOrNull { it.key == key }?.title ?: "" }
    val states by remember(key) { if (key == "recent") app.shelf.dao.recent() else app.shelf.dao.favorites() }.collectAsState(emptyList())
    val own by remember { app.shelf.dao.own() }.collectAsState(emptyList())
    val list by produceState<List<BookInfo>?>(null, c, key, states, own, version, query) {
        val all = when (key) {
            "favorites", "recent" -> states.mapNotNull { app.shelf.info(it.id) }
            "here" -> withContext(Dispatchers.IO) { val cat = app.shelf.catalog(); app.shelf.downloaded().mapNotNull { cat.book(it.first) } + cat.featured.filter { it.bundled } }
            "own" -> own.map(app.shelf::info)
            else -> c?.of(key)
        }
        val words = words(query)
        value = if (words.isEmpty()) all else withContext(Dispatchers.Default) { all?.filter { b -> words.all { it in b.key } } }
    }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<OwnBook?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) app.scope.launch { adding = true; app.shelf.add(uri)?.let { toast(context, it) }; adding = false } }
    Page(title, back) {
        if (key == "own") item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ pick.launch(arrayOf("application/pdf", "application/epub+zip", "text/plain", "application/octet-stream")) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !adding) { Icon(Ico.Plus, null, Modifier.size(20.dp)); Text(if (adding) "يُنسخ الملف" else "إضافة كتاب من هاتفك", Modifier.padding(start = 8.dp)) }
            Muted("ملفات PDF وEPUB وTXT. تبقى في هاتفك ولا تُرسل إلى أي مكان.")
        } }
        val books = list
        if ((books?.size ?: 0) > 12 || query.isNotEmpty()) item { SearchField(query, "ابحث في هذا القسم") { query = it } }
        when {
            books == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() } }
            books.isEmpty() && query.isNotEmpty() -> item { Empty(Ico.Search, "لا يوجد كتاب بهذا الاسم هنا.") }
            books.isEmpty() -> item { Empty(Ico.Library, when (key) { "favorites" -> "افتح أي كتاب والمس النجمة ليظهر هنا."; "recent" -> "الكتب التي تقرؤها تظهر هنا مع موضعك فيها."; "own" -> "لم تضف ملفات بعد."; else -> "لا توجد كتب هنا." }) }
            else -> {
                item { Muted("${books.size} كتاب".local()) }
                items(books, key = { it.id }) { b ->
                    val t = transfers[b.id]; val s = states.firstOrNull { it.id == b.id }
                    val detail = when {
                        t != null -> when (t.state) { Move.RUNNING -> "يُنزّل ${(t.part * 100).toInt()}٪"; Move.WAITING -> "في انتظار التنزيل"; Move.PAUSED -> "التنزيل متوقف مؤقتاً"; Move.FAILED -> "توقف التنزيل" }
                        s != null && s.percent > 0 -> "قرأت ${percent(s.percent)}٪"
                        !b.own && app.shelf.here(b) -> "محفوظ على هاتفك"
                        else -> null
                    }
                    BookRow(b, detail, { if (b.own) IconButton({ removing = own.firstOrNull { it.id == b.id } }) { Icon(Ico.Delete, "حذف ${b.title}", tint = MaterialTheme.colorScheme.outline) } }) { go(if (b.own) readRoute(b) else "book/${b.id}") }
                }
            }
        }
    }
    removing?.let { o -> Confirm("حذف «${o.title}» من التطبيق؟", "تُحذف النسخة التي داخل التطبيق مع علاماتها وملاحظاتها. الملف الأصلي في هاتفك لا يتأثر.", "حذف", { removing = null }) { app.shelf.remove(o) } }
}

private fun words(q: String) = org.alwird.daily.library.Fold.of(q).split(' ').filter { it.isNotEmpty() }

@Composable
fun BookScreen(id: String, go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val c = rememberCatalog()
    val info by produceState<BookInfo?>(null, id, c) { value = app.shelf.info(id) }
    val b = info ?: return Page("", back) { item { if (c != null && !id.startsWith("own")) Empty(Ico.Library, "لم يعد هذا الكتاب في الفهرس.") } }
    val state by remember(id) { app.shelf.dao.watch(id) }.collectAsState(null)
    val transfers by app.shelf.transfers.collectAsState()
    val version by app.shelf.version.collectAsState()
    val here = remember(b, version, transfers[id] == null) { app.shelf.here(b) }
    val move = transfers[id]
    val exact by produceState<Long?>(null, b, here) { if (!here && c != null) value = withContext(Dispatchers.IO) { try { Fetch.size(app.shelf.url(b, c)) } catch (e: IOException) { null } } }
    val now by app.speaker.now.collectAsState()
    var asking by remember { mutableStateOf(false) }
    val favorite = state?.favorite == true
    Page("", back, actions = {
        IconButton({ app.scope.launch { app.shelf.remember(b); app.shelf.dao.favorite(id, !favorite) } }) { Icon(if (favorite) Ico.FavoriteOn else Ico.Favorite, if (favorite) "إزالة من المفضلة" else "إضافة إلى المفضلة", tint = MaterialTheme.colorScheme.tertiary) }
        IconButton({ shareText(context, "${b.title}\n${b.author}\nمن المكتبة الإسلامية في تطبيق الوِرد اليومي") }) { Icon(Ico.Share, "مشاركة اسم الكتاب") }
    }) {
        item { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Cover(b.title, b.author, b.section, 150.dp)
            Text(b.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(listOf(b.author, hijriDeath(b)).filter { it.isNotEmpty() }.joinToString("، ").local(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        } }
        item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val s = state
            if (here) {
                Button({ go(readRoute(b)) }, Modifier.fillMaxWidth().heightIn(min = 54.dp)) { Icon(Ico.Book, null, Modifier.size(22.dp)); Text(if ((s?.readAt ?: 0) > 0) "متابعة القراءة، ${percent(s!!.percent)}٪".local() else "قراءة", Modifier.padding(start = 8.dp)) }
                val mine = now?.takeIf { it.key == id }
                FilledTonalButton({ if (mine?.playing == true) app.speaker.pause() else listen(app, b, context) }, Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                    Icon(if (mine?.playing == true) Ico.Pause else Ico.Headphones, null, Modifier.size(22.dp))
                    Text(if (mine?.playing == true) "إيقاف القراءة الصوتية" else if ((s?.heardAt ?: 0) > 0) "متابعة الاستماع، ${percent(s!!.heardPercent)}٪".local() else "استمع إلى الكتاب", Modifier.padding(start = 8.dp))
                }
                if (!b.bundled && !b.own) TextButton({ asking = true }, Modifier.align(Alignment.CenterHorizontally)) { Icon(Ico.Delete, null, Modifier.size(18.dp)); Text("حذف من الهاتف", Modifier.padding(start = 6.dp)) }
            } else when (move?.state) {
                Move.RUNNING, Move.WAITING -> {
                    LinearProgressIndicator({ move.part }, Modifier.fillMaxWidth(), drawStopIndicator = {})
                    Muted((if (move.state == Move.WAITING) "في انتظار اكتمال تنزيل آخر" else "${megabytes(move.got)} من ${megabytes(move.whole)}").local())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton({ app.shelf.pause(id) }, Modifier.weight(1f)) { Icon(Ico.Pause, null, Modifier.size(18.dp)); Text("إيقاف مؤقت", Modifier.padding(start = 6.dp)) }
                        OutlinedButton({ app.shelf.cancel(id) }, Modifier.weight(1f)) { Text("إلغاء") }
                    }
                }
                else -> {
                    if (move?.state == Move.FAILED) Text(move.error, color = MaterialTheme.colorScheme.error)
                    Button({ app.shelf.download(b) }, Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                        Icon(Ico.Download, null, Modifier.size(22.dp))
                        Text(if (move != null) "استئناف التنزيل" else exact.let { if (it != null) "تنزيل، ${megabytes(it)}" else "تنزيل، نحو ${megabytes(b.roughBytes)}" }.local(), Modifier.padding(start = 8.dp))
                    }
                    if (move != null && move.got > 0) Row(verticalAlignment = Alignment.CenterVertically) { Muted("نزل ${megabytes(move.got)} من ${megabytes(move.whole)}".local(), Modifier.weight(1f)); TextButton({ app.shelf.cancel(id) }) { Text("حذف ما نزل") } }
                    Muted(if ((s?.readAt ?: 0) > 0) "موضعك وعلاماتك محفوظة، وتعود مع التنزيل." else "بعد التنزيل تقرؤه وتستمع إليه بلا إنترنت.")
                }
            }
        } }
        if (!b.own) item { Panel {
            Text("عن هذه النسخة", style = MaterialTheme.typography.titleMedium)
            val section = c?.sections?.firstOrNull { it.key == b.section }?.title
            for ((k, v) in listOf("القسم" to section, "المذهب أو المدرسة" to b.school, "الطبعة" to b.edition, "عدد الحروف" to "%,d".format(java.util.Locale.US, b.chars)))
                if (!v.isNullOrEmpty()) Text("$k: $v".local(), style = MaterialTheme.typography.bodyMedium)
            Muted("النص الكامل من مدونة OpenITI (الإصدار 2025.1.9)، رخصة CC BY-NC-SA 4.0. الكتاب نفسه في الملك العام. قد يقع في الرقمنة خطأ نادر، فالمعتمد هو المطبوع.".local())
        } }
    }
    if (asking) Confirm("حذف «${b.title}» من الهاتف؟", "يبقى موضع قراءتك وعلاماتك وملاحظاتك محفوظة، ويمكنك تنزيله مرة أخرى مجاناً.", "حذف", { asking = false }) { app.shelf.delete(id) }
}

/** Search by title and author, or inside the text of the books on the phone. */
@Composable
fun FindScreen(go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val c = rememberCatalog()
    var query by rememberSaveable { mutableStateOf("") }
    var inside by rememberSaveable { mutableStateOf(false) }
    val hits = remember { mutableStateListOf<Pair<BookInfo, List<Pair<Int, String>>>>() }
    var progress by remember { mutableStateOf(0 to 0) }
    val books by produceState<List<BookInfo>?>(null, c, query) { value = null; delay(200); value = withContext(Dispatchers.Default) { c?.search(query) } }
    LaunchedEffect(query, inside) {
        hits.clear(); progress = 0 to 0
        if (!inside || query.trim().length < 3) return@LaunchedEffect
        delay(600)
        app.shelf.searchInside(query, { b, l -> app.scope.launch { if (inside) hits += b to l } }, { i, n -> app.scope.launch { progress = i to n } })
    }
    Page("البحث في المكتبة", back) {
        item { SearchField(query, if (inside) "كلمة أو عبارة من النص" else "اسم كتاب أو مؤلف") { query = it } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(!inside, { inside = false }, { Text("الكتب والمؤلفون") }); FilterChip(inside, { inside = true }, { Text("نصوص كتب هاتفي") }) } }
        if (!inside) {
            val list = books
            if (query.isBlank()) item { Empty(Ico.Search, "ابحث في ${c?.books?.size ?: 0} كتاباً باسم الكتاب أو المؤلف.".local()) }
            else if (list != null) {
                if (list.isEmpty()) item { Empty(Ico.Search, "لا يوجد كتاب بهذا الاسم في المكتبة.") } else item { Muted("${list.size} نتيجة".local()) }
                items(list.take(200), key = { it.id }) { b -> BookRow(b) { go("book/${b.id}") } }
            }
        } else {
            if (query.trim().length < 3) item { Empty(Ico.Search, "اكتب ثلاثة أحرف على الأقل للبحث داخل الكتب المحفوظة على هاتفك.") }
            else {
                val (i, n) = progress
                if (n > 0 && i < n) item { Column { LinearProgressIndicator({ i.toFloat() / n }, Modifier.fillMaxWidth(), drawStopIndicator = {}); Muted("يبحث في الكتاب ${i + 1} من $n".local()) } }
                if (n > 0 && i == n && hits.isEmpty()) item { Empty(Ico.Search, "لم يرد هذا النص في الكتب المحفوظة على هاتفك.") }
                for ((b, l) in hits) {
                    item(key = "h${b.id}") { SectionTitle("${b.title}، ${if (l.size >= 50) "أول 50" else "${l.size}"} موضع".local()) }
                    items(l.take(8), key = { "${b.id}/${it.first}" }) { (at, text) -> Panel(onClick = { go("read/${b.id}/$at?q=${android.net.Uri.encode(query)}") }) { Snippet(text, query) } }
                }
            }
        }
    }
}

@Composable
fun Snippet(text: String, query: String) {
    val lit = MaterialTheme.colorScheme.tertiaryContainer
    val shown = remember(text, query) {
        val q = org.alwird.daily.library.Fold.of(query)
        val hit = org.alwird.daily.library.Fold.find(text, q).firstOrNull() ?: 0..0
        val a = (hit.first - 70).coerceAtLeast(0).let { if (it == 0) 0 else text.indexOf(' ', it).coerceIn(it, hit.first) }
        val z = (hit.last + 110).coerceAtMost(text.length)
        androidx.compose.ui.text.buildAnnotatedString {
            if (a > 0) append("…"); val base = length - a
            append(text, a, z); if (z < text.length) append("…")
            if (q.isNotEmpty()) addStyle(androidx.compose.ui.text.SpanStyle(background = lit), base + hit.first, (base + hit.last + 1).coerceAtMost(length))
        }
    }
    Text(shown, style = tafsirStyle(16f))
}

private fun minutes(seconds: Int): String = (seconds / 60).let { if (it >= 60) "${it / 60} س ${it % 60} د" else "$it دقيقة" }

@Composable
fun ReadingStatsScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val days by remember { app.shelf.dao.days() }.collectAsState(emptyList())
    var span by rememberSaveable { mutableIntStateOf(7) }
    val today = LocalDate.now()
    val shown = days.filter { LocalDate.parse(it.day) > today.minusDays(span.toLong()) }
    val byDay = shown.associateBy { it.day }
    Page("إحصائيات القراءة", back) {
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((n, t) in listOf(1 to "اليوم", 7 to "الأسبوع", 30 to "الشهر")) FilterChip(span == n, { span = n }, { Text(t) }) } }
        item { Panel { Row(Modifier.fillMaxWidth()) {
            for ((v, t) in listOf(minutes(shown.sumOf { it.seconds }) to "قراءة", minutes(shown.sumOf { it.heard }) to "استماع", "${shown.count { it.seconds + it.heard >= 60 }}" to "أيام قراءة"))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(v.local(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center); Muted(t) }
        } } }
        if (span > 1) item { Panel {
            Text("دقائق القراءة والاستماع", style = MaterialTheme.typography.titleMedium)
            val top = shown.maxOfOrNull { it.seconds + it.heard }?.coerceAtLeast(60) ?: 60
            Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(if (span > 7) 2.dp else 8.dp), verticalAlignment = Alignment.Bottom) {
                for (i in span - 1 downTo 0) {
                    val d = today.minusDays(i.toLong()); val r: DayReading? = byDay[d.toString()]
                    val all = (r?.seconds ?: 0) + (r?.heard ?: 0)
                    Column(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "${d.dayOfMonth}: ${all / 60} دقيقة" }, Arrangement.Bottom, Alignment.CenterHorizontally) {
                        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomCenter) { Column(Modifier.fillMaxWidth().fillMaxHeight((all.toFloat() / top).coerceAtLeast(.015f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            if ((r?.heard ?: 0) > 0) Box(Modifier.fillMaxWidth().weight(r!!.heard.toFloat()).background(MaterialTheme.colorScheme.tertiary))
                            if ((r?.seconds ?: 0) > 0) Box(Modifier.fillMaxWidth().weight(r!!.seconds.toFloat()).background(MaterialTheme.colorScheme.primary))
                        } }
                        if (span <= 7) Text(d.dayOfMonth.local(), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Legend(MaterialTheme.colorScheme.primary, "قراءة"); Legend(MaterialTheme.colorScheme.tertiary, "استماع") }
        } }
        if (days.isEmpty()) item { Muted("تُحسب الدقائق وأنت في صفحة الكتاب أو تستمع إليه، وتبقى على هاتفك وحدك.") }
    }
}

@Composable private fun Legend(color: Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color)); Muted(text, Modifier.padding(start = 6.dp)) }

@Composable
fun StorageScreen(go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val c = rememberCatalog()
    val version by app.shelf.version.collectAsState()
    val tafsirs by app.tafsir.version.collectAsState()
    val files by produceState(emptyList<Pair<String, Long>>(), version) { value = withContext(Dispatchers.IO) { app.shelf.downloaded().sortedByDescending { it.second } } }
    val sizes by produceState(0L to 0L, version, tafsirs) { value = withContext(Dispatchers.IO) { app.shelf.bytes() to app.tafsir.bytes() } }
    val free = remember(version) { app.filesDir.usableSpace }
    var busy by remember { mutableStateOf(false) }; var answer by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf<BookInfo?>(null) }; var all by remember { mutableStateOf(false) }
    Page("التخزين وتحديث الفهرس", back) {
        item { Panel {
            Text("فهرس الكتب", style = MaterialTheme.typography.titleMedium)
            Muted("تضاف الكتب الجديدة إلى الفهرس دون تحديث التطبيق.")
            FilledTonalButton({ busy = true; app.scope.launch { answer = app.shelf.refresh(); busy = false } }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) { Icon(Ico.Reset, null, Modifier.size(20.dp)); Text(if (busy) "يتحقق من الفهرس" else "تحديث الفهرس", Modifier.padding(start = 8.dp)) }
            answer?.let { Text(it.local(), style = MaterialTheme.typography.bodyMedium) }
        } }
        item { Panel {
            Text("المساحة", style = MaterialTheme.typography.titleMedium)
            for ((k, v) in listOf("الكتب" to sizes.first, "التفاسير" to sizes.second, "المتاح في الهاتف" to free)) Row(Modifier.fillMaxWidth()) { Text(k, Modifier.weight(1f)); Text((if (v == 0L) "0" else megabytes(v)).local()) }
            TextButton({ go("tafsirs") }) { Text("إدارة التفاسير") }
        } }
        if (files.isNotEmpty() && c != null) {
            item { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { SectionTitle("الكتب المحفوظة") }; TextButton({ all = true }) { Text("حذف الكل") } } }
            items(files, key = { it.first }) { (id, size) -> c.book(id)?.let { b -> BookRow(b, megabytes(size), { IconButton({ asking = b }) { Icon(Ico.Delete, "حذف ${b.title}", tint = MaterialTheme.colorScheme.outline) } }) { go("book/$id") } } }
        }
        item { Muted("حذف الكتاب يزيل ملفه فقط، ويبقى موضع قراءتك وعلاماتك وملاحظاتك.") }
    }
    asking?.let { b -> Confirm("حذف «${b.title}»؟", "يبقى موضعك وعلاماتك محفوظة.", "حذف", { asking = null }) { app.shelf.delete(b.id) } }
    if (all) Confirm("حذف كل الكتب المحفوظة؟", "تبقى الكتب المضمّنة في التطبيق ومواضع قراءتك وعلاماتك.", "حذف", { all = false }) { files.forEach { app.shelf.delete(it.first) } }
}
