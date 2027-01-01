package org.alwird.daily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.alwird.daily.data.BookFace
import org.alwird.daily.data.PageTone
import org.alwird.daily.data.Settings
import org.alwird.daily.library.BookInfo
import org.alwird.daily.library.BookText
import org.alwird.daily.library.Fold
import org.alwird.daily.library.Kind
import org.alwird.daily.library.Mark
import org.alwird.daily.library.MarkKind
import org.alwird.daily.library.Paragraph
import org.alwird.daily.speech.Segments
import org.alwird.daily.wird
import java.io.IOException

/** Paper and ink of the reading page. */
private class Paper(val back: Color, val ink: Color, val soft: Color, val accent: Color, val lit: Color, val marks: List<Color>)
private val White = Paper(Color(0xFFFFFDF8), Color(0xFF1E2621), Color(0xFF6A6B5E), Color(0xFF7D611D), Color(0xFFF1E3BF), listOf(Color(0xFFFFE58A), Color(0xFFBDE7C2), Color(0xFFBEDDF2), Color(0xFFF6C6CC)))
private val Sepia = Paper(Color(0xFFF3E6CC), Color(0xFF43341F), Color(0xFF7D6B4C), Color(0xFF7A4F12), Color(0xFFE0C78F), listOf(Color(0xFFF2D36B), Color(0xFFB5D3A0), Color(0xFFAACBD6), Color(0xFFE8B2A6)))
private val Night = Paper(Color(0xFF0D1512), Color(0xFFD9D3C2), Color(0xFF979C8E), Color(0xFFD9BB74), Color(0xFF4D3D14), listOf(Color(0xFF6B5A10), Color(0xFF26543A), Color(0xFF24485E), Color(0xFF6A3139)))
private val colorNames = listOf("أصفر", "أخضر", "أزرق", "وردي")

@Composable
private fun paper(set: Settings): Paper = when (set.pageTone) {
    PageTone.DAY -> White; PageTone.SEPIA -> Sepia; PageTone.NIGHT -> Night
    PageTone.AUTO -> if (when (set.theme) { org.alwird.daily.data.ThemeMode.AUTO -> isSystemInDarkTheme(); org.alwird.daily.data.ThemeMode.LIGHT -> false; else -> true }) Night else White
}

private fun family(f: BookFace) = when (f) { BookFace.AMIRI -> Amiri; BookFace.NASKH -> Naskh; BookFace.PLEX -> PlexArabic }
private fun bookStyle(set: Settings, by: Float = 1f) = TextStyle(fontFamily = family(set.bookFace), fontSize = (set.bookFont * by).sp, lineHeight = (set.bookFont * by * 1.8f).sp)

private sealed interface Opened { data object Wait : Opened; class Book(val info: BookInfo, val text: BookText, val at: Int) : Opened; class Failed(val text: String, val missing: Boolean) : Opened }

@Composable
fun ReaderScreen(id: String, at: Int, query: String, go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val opened by produceState<Opened>(Opened.Wait, id) {
        value = try {
            val info = app.shelf.info(id) ?: throw IOException("unknown")
            val text = app.shelf.open(id)
            app.shelf.remember(info)
            Opened.Book(info, text, (if (at >= 0) at else app.shelf.dao.book(id)?.para ?: 0).coerceIn(0, text.size - 1))
        } catch (e: IOException) { Opened.Failed(if (e is org.alwird.daily.library.Shelf.NotHere) "هذا الكتاب ليس على هاتفك الآن. نزّله لتتابع من حيث وقفت." else "تعذر فتح الكتاب. احذفه ثم نزّله مرة أخرى.", !id.startsWith("own")) }
    }
    when (val o = opened) {
        Opened.Wait -> Page("", back) { item { Column(Modifier.fillMaxWidth().padding(60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { CircularProgressIndicator(); Muted("يُفتح الكتاب") } } }
        is Opened.Failed -> Page("", back) { item { Empty(Ico.Library, o.text) }; if (o.missing) item { Button({ go("book/$id") }, Modifier.fillMaxWidth()) { Text("صفحة الكتاب") } } }
        is Opened.Book -> { DisposableEffect(o) { onDispose { o.text.close() } }; Reader(o.info, o.text, o.at, query, go, back) }
    }
}

private enum class Pane { NONE, INDEX, SEARCH, LOOK }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Reader(info: BookInfo, book: BookText, start: Int, query: String, go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val set = LocalSettings.current
    val look = paper(set)
    val dao = app.shelf.dao
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState(start)
    val marks by remember(info.id) { dao.marks(info.id) }.collectAsState(emptyList())
    val byPara = remember(marks) { marks.groupBy { it.para } }
    val now by app.speaker.now.collectAsState()
    val speaking = now?.takeIf { it.key == info.id }
    var pane by remember { mutableStateOf(Pane.NONE) }
    var chosen by rememberSaveable { mutableIntStateOf(-1) }
    var found by rememberSaveable { mutableStateOf(query) }
    val first by remember { derivedStateOf { list.firstVisibleItemIndex.coerceIn(0, book.size - 1) } }
    val bottom by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0).coerceIn(0, book.size - 1) } }
    val part = if (bottom >= book.size - 1) 1f else bottom.toFloat() / book.size
    val life = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) { snapshotFlow { first to bottom }.collectLatest { (a, z) -> delay(400); app.scope.launch { dao.read(info.id, a, if (z >= book.size - 1) 1f else z.toFloat() / book.size, System.currentTimeMillis()) } } }
    LaunchedEffect(Unit) { life.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(15_000); app.shelf.spend(info.id, seconds = 15) } } }
    // Follow the voice, but not while the reader scrolls by hand.
    LaunchedEffect(speaking?.para) {
        val p = speaking?.para ?: return@LaunchedEffect
        if (speaking.playing && !list.isScrollInProgress && list.layoutInfo.visibleItemsInfo.none { it.index == p && it.offset >= 0 && it.offset < list.layoutInfo.viewportEndOffset * 2 / 3 }) list.animateScrollToItem(p)
    }
    fun jump(to: Int) { pane = Pane.NONE; scope.launch { list.scrollToItem(to) } }

    Column(Modifier.fillMaxSize().background(look.back).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Ico.Back, "رجوع", tint = look.ink) }
            Column(Modifier.weight(1f)) {
                Text(info.title, Modifier.semantics { heading() }, color = look.ink, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val chapter = remember(first / 4) { book.headings.lastOrNull { it.at <= first }?.title }
                if (chapter != null) Text(chapter, color = look.soft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val kept = marks.firstOrNull { it.kind == MarkKind.BOOKMARK && it.para in first..bottom }
            IconButton({ app.scope.launch { if (kept != null) dao.delete(kept) else dao.save(Mark(book = info.id, para = first, kind = MarkKind.BOOKMARK, quote = book.paragraph(first).text.take(120))) } }) { Icon(if (kept != null) Ico.BookmarkOn else Ico.Bookmark, if (kept != null) "إزالة العلامة" else "وضع علامة هنا", tint = look.accent) }
        }
        LinearProgressIndicator({ part }, Modifier.fillMaxWidth(), color = look.accent, trackColor = look.soft.copy(alpha = .2f), drawStopIndicator = {})
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxWidth().weight(1f).testTag("book"), list, PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
            items(book.size) { i ->
                val p = remember(i) { book.paragraph(i) }
                Line(p, byPara[i].orEmpty(), found, speaking?.takeIf { it.para == i }?.let { it.from until it.to }, look, set) { chosen = i }
            }
        }
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
            if (speaking != null) Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { SpeechControls(go) }
            HorizontalDivider(color = look.soft.copy(alpha = .25f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), Arrangement.SpaceBetween) {
                Text((book.page(first)?.let { (v, n) -> if (v > 1 || (book.page(book.size - 1)?.first ?: 1) > 1) "الجزء $v، الصفحة $n" else "الصفحة $n" } ?: "").local(), color = look.soft, style = MaterialTheme.typography.labelMedium)
                Text("${percent(part)}٪".local(), color = look.soft, style = MaterialTheme.typography.labelMedium)
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.SpaceEvenly) {
                Tool(Ico.List, "الفهرس", look) { pane = Pane.INDEX }
                Tool(Ico.Search, "بحث", look) { pane = Pane.SEARCH }
                Tool(Ico.Font, "المظهر", look) { pane = Pane.LOOK }
                Tool(if (speaking?.playing == true) Ico.Pause else Ico.Headphones, if (speaking?.playing == true) "إيقاف" else "استمع", look) { if (speaking != null) app.speaker.toggle() else listen(app, info, context, first) }
            }
        }
    }

    if (pane != Pane.NONE) ModalBottomSheet({ pane = Pane.NONE }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        when (pane) {
            Pane.INDEX -> Index(book, marks, first, ::jump) { m -> app.scope.launch { dao.delete(m) } }
            Pane.SEARCH -> Search(book, found) { q, to -> found = q; jump(to) }
            else -> Look(set)
        }
    }
    if (chosen >= 0) ModalBottomSheet({ chosen = -1 }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        Actions(info, chosen, book.paragraph(chosen), byPara[chosen].orEmpty(), look, go) { chosen = -1 }
    }
}

@Composable
private fun Tool(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, look: Paper, use: () -> Unit) = Column(
    Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = use).widthIn(min = 72.dp).padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
) { Icon(icon, null, Modifier.size(24.dp), tint = look.accent); Text(title, color = look.ink, style = MaterialTheme.typography.labelMedium) }

private fun styled(text: String, marks: List<Mark>, query: String, spoken: IntRange?, look: Paper): AnnotatedString = buildAnnotatedString {
    append(text)
    fun style(s: SpanStyle, a: Int, z: Int) { val x = a.coerceIn(0, text.length); val y = z.coerceIn(0, text.length); if (y > x) addStyle(s, x, y) }
    for (m in marks) when (m.kind) {
        MarkKind.HIGHLIGHT -> style(SpanStyle(background = look.marks[m.color.coerceIn(0, 3)]), m.start, m.end)
        MarkKind.NOTE -> style(SpanStyle(textDecoration = TextDecoration.Underline), m.start, m.end)
    }
    if (query.isNotBlank()) for (r in Fold.find(text, Fold.of(query))) style(SpanStyle(background = look.lit, fontWeight = FontWeight.Bold), r.first, r.last + 1)
    if (spoken != null) style(SpanStyle(background = look.lit), spoken.first, spoken.last + 1)
}

@Composable
private fun Line(p: Paragraph, marks: List<Mark>, query: String, spoken: IntRange?, look: Paper, set: Settings, choose: () -> Unit) {
    val shown = remember(p, marks, query, spoken, look) { styled(p.text, marks, query, spoken, look) }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClickLabel = "خيارات الفقرة", onClick = choose)) {
        when (p.kind) {
            Kind.HEAD -> Text(shown, Modifier.fillMaxWidth().padding(top = if (p.level <= 1) 20.dp else 14.dp, bottom = 6.dp).semantics { heading() }, color = look.accent, style = bookStyle(set, if (p.level <= 1) 1.25f else 1.1f).copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
            Kind.LABEL -> Text(shown, Modifier.fillMaxWidth().padding(top = 8.dp), color = look.accent, style = bookStyle(set, .8f), textAlign = TextAlign.Center)
            Kind.NOTE -> Text(shown, Modifier.fillMaxWidth().padding(vertical = 4.dp), color = look.soft, style = bookStyle(set, .78f))
            // The last line of a piece that goes on below is not stretched, so the cut stays nearly invisible.
            else -> Text(shown, Modifier.fillMaxWidth().padding(top = if (p.kind == Kind.MORE) 0.dp else 6.dp), color = look.ink, style = bookStyle(set), textAlign = if (" ... " in p.text && p.text.length < 120) TextAlign.Center else TextAlign.Justify)
        }
        for (m in marks) if (m.note.isNotEmpty()) Row(Modifier.padding(vertical = 4.dp).clip(MaterialTheme.shapes.small).background(look.lit.copy(alpha = .5f)).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Ico.Note, "ملاحظتك", Modifier.size(18.dp), tint = look.accent); Text(m.note, color = look.ink, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** What can be done with a paragraph, or with some of its sentences. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(info: BookInfo, para: Int, p: Paragraph, marks: List<Mark>, look: Paper, go: (String) -> Unit, close: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val dao = app.shelf.dao
    val pieces = remember(p) { Segments.ranges(p.text) }
    var from by remember { mutableIntStateOf(0) }; var to by remember { mutableIntStateOf(pieces.lastIndex) }
    val a = pieces.getOrNull(from)?.first ?: 0; val z = (pieces.getOrNull(to)?.last ?: (p.text.length - 1)) + 1
    val quote = p.text.substring(a, z)
    val source = "$quote\n\n${info.title}، ${info.author}"
    val old = marks.firstOrNull { it.note.isNotEmpty() }
    var note by remember { mutableStateOf(old?.note.orEmpty()) }; var writing by remember { mutableStateOf(false) }
    fun save(m: Mark) { app.scope.launch { dao.save(m) }; close() }
    LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ listen(app, info, context, para); close() }) { Icon(Ico.Headphones, null, Modifier.size(18.dp)); Text("استمع من هنا", Modifier.padding(start = 6.dp)) }
            FilledTonalButton({ copyText(context, source); close() }) { Icon(Ico.Copy, null, Modifier.size(18.dp)); Text("نسخ", Modifier.padding(start = 6.dp)) }
            FilledTonalButton({ shareText(context, source); close() }) { Icon(Ico.Share, null, Modifier.size(18.dp)); Text("مشاركة", Modifier.padding(start = 6.dp)) }
            FilledTonalButton({ save(Mark(book = info.id, para = para, kind = MarkKind.BOOKMARK, quote = p.text.take(120))) }) { Icon(Ico.Bookmark, null, Modifier.size(18.dp)); Text("علامة", Modifier.padding(start = 6.dp)) }
            FilledTonalButton({ writing = true }) { Icon(Ico.Note, null, Modifier.size(18.dp)); Text(if (old != null) "تعديل الملاحظة" else "ملاحظة", Modifier.padding(start = 6.dp)) }
        } }
        if (writing) item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(note, { note = it.take(2000) }, Modifier.fillMaxWidth(), label = { Text("ملاحظتك") }, minLines = 2, shape = MaterialTheme.shapes.medium)
            Button({ save((old ?: Mark(book = info.id, para = para, kind = MarkKind.NOTE, start = a, end = z, quote = quote.take(200))).copy(note = note.trim())) }, enabled = note.isNotBlank()) { Text("حفظ الملاحظة") }
        } }
        item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("تظليل", style = MaterialTheme.typography.titleSmall)
            look.marks.forEachIndexed { i, c -> Box(Modifier.size(44.dp).clip(CircleShape).background(c).clickable { save(Mark(book = info.id, para = para, kind = MarkKind.HIGHLIGHT, start = a, end = z, quote = quote.take(200), color = i)) }.semantics { contentDescription = "تظليل ${colorNames[i]}" }) }
        } }
        if (marks.isNotEmpty()) item { TextButton({ app.scope.launch { marks.forEach { dao.delete(it) } }; close() }) { Icon(Ico.Delete, null, Modifier.size(18.dp)); Text("إزالة ما على هذه الفقرة من تظليل وملاحظات", Modifier.padding(start = 6.dp)) } }
        if (pieces.size > 1) {
            item { Muted("المس جملة لتختارها وحدها، ثم جملة أخرى لتمد الاختيار إليها.") }
            itemsIndexed(pieces) { i, r ->
                val on = i in from..to
                Text(p.text.substring(r), Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(if (on) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow).clickable {
                    if (from == 0 && to == pieces.lastIndex) { from = i; to = i } else if (from == i && to == i) { from = 0; to = pieces.lastIndex } else { from = minOf(from, i); to = maxOf(to, i) }
                }.padding(8.dp), style = tafsirStyle(17f))
            }
        } else item { Text(p.text, style = tafsirStyle(17f)) }
    }
}

@Composable
private fun Index(book: BookText, marks: List<Mark>, here: Int, jump: (Int) -> Unit, delete: (Mark) -> Unit) {
    val set = LocalSettings.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val all = book.headings
    val shown = remember(query) { val q = Fold.of(query); if (q.isEmpty()) all else all.filter { q in Fold.of(it.title) } }
    val at = remember { all.indexOfLast { it.at <= here }.coerceAtLeast(0) }
    Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(tab == 0, { tab = 0 }, { Text("الفهرس") }); FilterChip(tab == 1, { tab = 1 }, { Text("علاماتي وملاحظاتي") }) }
        if (tab == 0) {
            if (all.size > 20) SearchField(query, "ابحث في العناوين") { query = it }
            if (all.isEmpty()) Empty(Ico.List, "ليس في هذه النسخة عناوين. استخدم البحث للوصول إلى موضع بعينه.")
            LazyColumn(Modifier.weight(1f), rememberLazyListState((at - 2).coerceAtLeast(0)), PaddingValues(bottom = 24.dp)) {
                items(shown, key = { it.at }) { h ->
                    val on = h == all.getOrNull(at)
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).clickable { jump(h.at) }.heightIn(min = 46.dp).padding(start = (8 + 14 * (h.level - 1)).dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(h.title, Modifier.weight(1f), style = if (h.level <= 1) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
                        book.page(h.at)?.let { Muted(it.second.local(), Modifier.padding(start = 8.dp)) }
                    }
                }
            }
        } else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (marks.isEmpty()) item { Empty(Ico.Bookmark, "المس أي فقرة أثناء القراءة لتظللها أو تكتب عليها ملاحظة أو تضع علامة.") }
            items(marks, key = { it.id }) { m -> Panel(onClick = { jump(m.para) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(when { m.note.isNotEmpty() -> Ico.Note; m.kind == MarkKind.HIGHLIGHT -> Ico.Marker; else -> Ico.BookmarkOn }, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.tertiary)
                    Column(Modifier.weight(1f)) {
                        if (m.note.isNotEmpty()) Text(m.note, style = MaterialTheme.typography.titleSmall)
                        Text(m.quote, style = tafsirStyle(15f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        book.page(m.para)?.let { Muted(digits("الصفحة ${it.second}", set)) }
                    }
                    IconButton({ delete(m) }) { Icon(Ico.Delete, "حذف", tint = MaterialTheme.colorScheme.outline) }
                }
            } }
        }
    }
}

@Composable
private fun Search(book: BookText, before: String, jump: (String, Int) -> Unit) {
    var query by remember { mutableStateOf(before) }
    val hits by produceState<List<Pair<Int, String>>?>(null, query) {
        value = null
        val q = Fold.of(query)
        if (q.length < 2) return@produceState
        delay(350)
        value = withContext(Dispatchers.IO) { val out = ArrayList<Pair<Int, String>>(); book.scan { i, p -> if (q in Fold.of(p.text)) out += i to p.text; out.size < 300 }; out }
    }
    Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(query, "ابحث في هذا الكتاب") { query = it }
        val l = hits
        if (Fold.of(query).length >= 2) { if (l == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else Muted((if (l.size >= 300) "أول 300 موضع" else "${l.size} موضع").local()) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(l.orEmpty(), key = { it.first }) { (at, text) -> Panel(onClick = { jump(query, at) }) { Snippet(text, query); book.page(at)?.let { Muted("الجزء ${it.first}، الصفحة ${it.second}".local()) } } }
            if (l != null && l.isEmpty()) item { Empty(Ico.Search, "لم يرد هذا النص في الكتاب.") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Look(set: Settings) {
    val app = LocalContext.current.wird
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("حجم الخط", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ app.edit { it.copy(bookFont = (it.bookFont - 1).coerceAtLeast(14f)) } }) { Icon(Ico.Minus, "تصغير خط الكتاب") }
            var size by remember(set.bookFont) { mutableStateOf(set.bookFont) }
            Slider(size, { size = it }, Modifier.weight(1f), valueRange = 14f..40f, onValueChangeFinished = { app.edit { it.copy(bookFont = size) } })
            IconButton({ app.edit { it.copy(bookFont = (it.bookFont + 1).coerceAtMost(40f)) } }) { Icon(Ico.Plus, "تكبير خط الكتاب") }
        }
        Text("الخط", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (f in BookFace.entries) FilterChip(set.bookFace == f, { app.edit { it.copy(bookFace = f) } }, { Text(f.title, fontFamily = family(f)) }) }
        Text("لون الصفحة", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (t in PageTone.entries) FilterChip(set.pageTone == t, { app.edit { it.copy(pageTone = t) } }, { Text(t.title) }) }
        val look = paper(set)
        Text("الحمد لله الذي بنعمته تتم الصالحات", Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(look.back).padding(16.dp), color = look.ink, style = bookStyle(set), textAlign = TextAlign.Center)
    }
}
