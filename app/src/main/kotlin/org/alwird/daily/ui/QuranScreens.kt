package org.alwird.daily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.alwird.daily.data.Ayah
import org.alwird.daily.data.Bookmark
import org.alwird.daily.data.Content
import org.alwird.daily.data.SearchHit
import org.alwird.daily.recitation.Reciters
import org.alwird.daily.wird

private fun quranStyle(size: Float) = TextStyle(fontFamily = AmiriQuran, fontSize = size.sp, lineHeight = (size * 2.15f).sp)

@Composable
fun QuranScreen(go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val marks by remember { app.dao.bookmarks() }.collectAsState(emptyList())
    val surahs = app.content.surahs
    val hits by produceState<List<SearchHit>?>(null, query) { value = null; delay(250); value = app.content.search(query) }
    Page("القرآن الكريم") {
        item { SearchField(query, "ابحث في القرآن") { query = it } }
        if (query.isNotBlank()) {
            val list = hits
            if (list != null) {
                if (list.isEmpty()) item { Empty(Ico.Search, "لا توجد آية بهذا النص. اكتب كلمتين متتاليتين بالإملاء المعتاد.") }
                else item { Muted((if (list.size == 200) "أول 200 نتيجة" else "${list.size} نتيجة").local()) }
                items(list, key = { "${it.ayah.surah}:${it.ayah.number}" }) { h ->
                    Panel(onClick = { go("surah/${h.ayah.surah}/${h.ayah.number}") }) { Text(h.ayah.text, style = quranStyle(21f)); Muted("${h.surahName}، الآية ${h.ayah.number}".local()) }
                }
            }
            return@Page
        }
        if (set.readSurah > 0) item {
            NavRow(Ico.Book, "متابعة القراءة", "سورة ${surahs[set.readSurah - 1].name}، الآية ${set.readAyah}".local()) { go("surah/${set.readSurah}/${set.readAyah}") }
        }
        item { NavRow(Ico.Sound, "التلاوة الصوتية", "القارئ: ${Reciters.of(set.reciter).name}") { go("recitation/${set.readSurah.coerceAtLeast(1)}") } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("السور", "الأجزاء", "العلامات").forEachIndexed { i, t -> FilterChip(tab == i, { tab = i }, { Text(t) }) } } }
        when (tab) {
            0 -> items(surahs, key = { it.number }) { s ->
                Panel(onClick = { go("surah/${s.number}/1") }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Number(s.number)
                        Text(s.name, Modifier.weight(1f), style = dhikrStyle(22))
                        Muted("${s.place}، آياتها ${s.ayahs}".local())
                    }
                }
            }
            1 -> items(30, key = { "j$it" }) { i ->
                val (s, a) = Content.juz[i]
                Panel(onClick = { go("surah/$s/$a") }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Number(i + 1); Text("الجزء ${i + 1}".local(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Muted("${surahs[s - 1].name}، الآية $a".local())
                    }
                }
            }
            else -> {
                if (marks.isEmpty()) item { Empty(Ico.Bookmark, "المس أي آية أثناء القراءة لتضع عليها علامة.") }
                items(marks, key = { "m${it.surah}:${it.ayah}" }) { m -> NavRow(Ico.BookmarkOn, "سورة ${surahs[m.surah - 1].name}", "الآية ${m.ayah}".local()) { go("surah/${m.surah}/${m.ayah}") } }
            }
        }
        item { Muted("نص المصحف من مشروع تنزيل (tanzil.net) برواية حفص عن عاصم.") }
    }
}

@Composable private fun Number(n: Int) = Box(Modifier.size(44.dp), Alignment.Center) {
    Icon(Ico.Star, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.tertiary.copy(alpha = .28f)); Text(n.local(), style = MaterialTheme.typography.labelMedium)
}

@Composable
fun SurahScreen(number: Int, ayah: Int, go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val set = LocalSettings.current
    val surah = app.content.surahs[number - 1]
    val list by produceState(emptyList<Ayah>(), number) { value = app.content.surah(number) }
    if (list.isEmpty()) return Page("سورة ${surah.name}", back) {}
    val marks by remember { app.dao.bookmarks() }.collectAsState(emptyList())
    // Item 0 is the surah heading, so ayah n is item n.
    val state = rememberLazyListState(if (ayah > 1) ayah else 0)
    val now by app.recitation.now.collectAsState()
    val playing = now?.takeIf { it.surah == number }
    // Follow the reciter, but not while the reader is scrolling by hand.
    LaunchedEffect(playing?.ayah) {
        val a = playing?.ayah ?: 0
        if (a > 0 && !state.isScrollInProgress && state.layoutInfo.visibleItemsInfo.none { it.index == a && it.offset >= 0 && it.offset + it.size <= state.layoutInfo.viewportEndOffset }) state.animateScrollToItem(a)
    }
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        snapshotFlow { state.firstVisibleItemIndex }.collectLatest { i -> delay(600); app.edit { it.copy(readSurah = number, readAyah = i.coerceIn(1, surah.ayahs)) } }
    }
    Page("سورة ${surah.name}", back, state, actions = {
        IconButton({ if (playing != null) app.recitation.toggle() else app.recitation.play(number) }) { Icon(if (playing?.playing == true) Ico.Pause else Ico.Sound, if (playing?.playing == true) "إيقاف التلاوة" else "استماع إلى السورة", tint = MaterialTheme.colorScheme.primary) }
        IconButton({ app.edit { it.copy(quranFont = (it.quranFont - 2).coerceAtLeast(18f)) } }) { Icon(Ico.Minus, "تصغير خط المصحف") }
        IconButton({ app.edit { it.copy(quranFont = (it.quranFont + 2).coerceAtMost(46f)) } }) { Icon(Ico.Plus, "تكبير خط المصحف") }
    }) {
        item(key = "head") {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Muted("${surah.place}، آياتها ${surah.ayahs}".local())
                TextButton({ go("recitation/$number") }) { Icon(Ico.Sound, null, Modifier.size(18.dp)); Text("القارئ: ${Reciters.of(set.reciter).name}", Modifier.padding(start = 6.dp)) }
                if (number != 1 && number != 9) Text(Content.BASMALA, style = quranStyle(set.quranFont), color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            }
        }
        items(list, key = { it.number }) { a ->
            val marked = marks.any { it.surah == number && it.ayah == a.number }
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(if (playing?.ayah == a.number) MaterialTheme.colorScheme.primaryContainer else if (chosen == a.number) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background)
                .clickable(onClickLabel = "خيارات الآية") { chosen = if (chosen == a.number) 0 else a.number }.padding(horizontal = 8.dp, vertical = 2.dp)) {
                // U+06DD draws the ornate end-of-ayah sign around the number in the Quran font.
                Text("${Content.displayText(a)} \u06DD${digits(a.number, set.copy(arabicDigits = true))}", Modifier.fillMaxWidth(), style = quranStyle(set.quranFont), color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Justify)
                if (marked || chosen == a.number) Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ app.scope.launch { Bookmark(number, a.number, System.currentTimeMillis()).let { if (marked) app.dao.delete(it) else app.dao.save(it) } } }) {
                        Icon(if (marked) Ico.BookmarkOn else Ico.Bookmark, if (marked) "إزالة العلامة" else "وضع علامة", tint = MaterialTheme.colorScheme.tertiary)
                    }
                    if (chosen == a.number) {
                        if (Reciters.of(set.reciter).byAyah) IconButton({ app.recitation.play(number, a.number) }) { Icon(Ico.Play, "استماع من هذه الآية") }
                        val quote = "﴿${Content.displayText(a)}﴾ [${surah.name}: ${a.number}]"
                        IconButton({ copyText(context, quote) }) { Icon(Ico.Copy, "نسخ الآية") }
                        IconButton({ shareText(context, quote) }) { Icon(Ico.Share, "مشاركة الآية") }
                    }
                }
            }
        }
        item(key = "nav") {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                if (number > 1) FilledTonalButton({ go("surah/${number - 1}/1") }) { Text(app.content.surahs[number - 2].name) } else Box(Modifier)
                if (number < 114) FilledTonalButton({ go("surah/${number + 1}/1") }) { Text(app.content.surahs[number].name) }
            }
        }
    }
}
