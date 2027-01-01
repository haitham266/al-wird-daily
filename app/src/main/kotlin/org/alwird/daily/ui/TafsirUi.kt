package org.alwird.daily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.alwird.daily.data.Bookmark
import org.alwird.daily.data.Content
import org.alwird.daily.library.Fetch
import org.alwird.daily.library.Move
import org.alwird.daily.library.Passage
import org.alwird.daily.library.TafsirBook
import org.alwird.daily.library.TafsirFavorite
import org.alwird.daily.recitation.Reciters
import org.alwird.daily.speech.Speaking
import org.alwird.daily.speech.TafsirScript
import org.alwird.daily.wird
import java.io.IOException

fun tafsirStyle(size: Float) = TextStyle(fontFamily = Naskh, fontSize = size.sp, lineHeight = (size * 1.8f).sp)

private val notes = Regex("""\[\[.*?]]""", RegexOption.DOT_MATCHES_ALL)

/** Notes of the editor in small print, and the words being read aloud lit. */
private fun styled(text: String, muted: Color, lit: Color, speaking: Speaking?): AnnotatedString = buildAnnotatedString {
    append(text)
    for (m in notes.findAll(text)) addStyle(SpanStyle(color = muted, fontSize = .78f.em()), m.range.first, m.range.last + 1)
    if (speaking != null) addStyle(SpanStyle(background = lit), speaking.from.coerceIn(0, text.length), speaking.to.coerceIn(0, text.length))
}
private fun Float.em() = androidx.compose.ui.unit.TextUnit(this, androidx.compose.ui.unit.TextUnitType.Em)

private sealed interface Found {
    data object Loading : Found
    data class Here(val passages: List<Passage>, val at: Int) : Found { val passage get() = passages[at] }
    data object Nothing : Found
    data class Failed(val text: String) : Found
}

/** Everything about one ayah: its commentary in the chosen tafsir, and the actions on the ayah itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TafsirSheet(openedSurah: Int, openedAyah: Int, openedTafsir: String, go: (String) -> Unit, dismiss: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val set = LocalSettings.current
    var surah by rememberSaveable(openedSurah, openedAyah) { mutableIntStateOf(openedSurah) }
    var ayah by rememberSaveable(openedSurah, openedAyah) { mutableIntStateOf(openedAyah) }
    var slug by rememberSaveable(openedTafsir) { mutableStateOf(openedTafsir) }
    val tafsir = app.tafsir.of(slug.ifEmpty { set.tafsir })
    var attempt by remember { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf(false) }
    val info = app.content.surahs[surah - 1]
    val text by produceState("", surah, ayah) { value = app.content.surah(surah)[ayah - 1].let(Content::displayText) }
    val found by produceState<Found>(Found.Loading, tafsir.slug, surah, ayah, attempt) {
        value = Found.Loading
        value = try {
            val list = if (surah > tafsir.lastSurah) emptyList() else app.tafsir.surah(tafsir, surah)
            val i = list.indexOfFirst { ayah in it.from..it.to }
            if (i < 0) Found.Nothing else Found.Here(list, i)
        } catch (e: IOException) { Found.Failed(Fetch.message(e)) }
    }
    val marks by remember { app.dao.bookmarks() }.collectAsState(emptyList())
    val favorites by remember { app.shelf.dao.tafsirFavorites() }.collectAsState(emptyList())
    val now by app.speaker.now.collectAsState()
    val here = found as? Found.Here
    val speaking = now?.takeIf { here != null && it.key == TafsirScript.key(tafsir, surah, here.passage.from) }
    val list = rememberLazyListState()
    LaunchedEffect(tafsir.slug, surah, here?.passage?.from) { list.scrollToItem(0) }

    // When the reader goes on to the next ayahs by itself, the sheet follows.
    var following by remember { mutableStateOf(false) }
    LaunchedEffect(speaking != null) { if (speaking != null) following = true }
    LaunchedEffect(now?.key) {
        val k = now?.key?.split('/') ?: return@LaunchedEffect
        if (following && k.size == 3 && k[0] == tafsir.slug && k[1].toInt() == surah) ayah = k[2].toInt()
    }
    fun move(by: Int) {
        following = false
        val p = here?.passage
        val next = if (by > 0) (p?.to ?: ayah) + 1 else (p?.from ?: ayah) - 1
        when {
            next in 1..info.ayahs -> ayah = next
            next > info.ayahs && surah < 114 -> { surah++; ayah = 1 }
            next < 1 && surah > 1 -> { surah--; ayah = app.content.surahs[surah - 1].ayahs }
        }
    }

    ModalBottomSheet(dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background, modifier = Modifier.testTag("tafsir")) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.9f)) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), list, PaddingValues(start = 18.dp, end = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "ayah") {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("سورة ${info.name}، الآية $ayah".local(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.tertiary)
                        Text(text, Modifier.fillMaxWidth().testTag("tafsir-ayah"), style = TextStyle(fontFamily = AmiriQuran, fontSize = set.quranFont.coerceAtMost(32f).sp, lineHeight = (set.quranFont.coerceAtMost(32f) * 2.1f).sp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
                        val marked = marks.any { it.surah == surah && it.ayah == ayah }
                        val quote = "﴿$text﴾ [${info.name}: $ayah]"
                        Row {
                            if (Reciters.of(set.reciter).follows) IconButton({ app.recitation.play(surah, ayah) }) { Icon(Ico.Play, "استماع من هذه الآية", tint = MaterialTheme.colorScheme.primary) }
                            IconButton({ app.scope.launch { Bookmark(surah, ayah, System.currentTimeMillis()).let { if (marked) app.dao.delete(it) else app.dao.save(it) } } }) { Icon(if (marked) Ico.BookmarkOn else Ico.Bookmark, if (marked) "إزالة العلامة" else "وضع علامة", tint = MaterialTheme.colorScheme.tertiary) }
                            IconButton({ copyText(context, quote) }) { Icon(Ico.Copy, "نسخ الآية") }
                            IconButton({ shareText(context, quote) }) { Icon(Ico.Share, "مشاركة الآية") }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                item(key = "who") {
                    FilledTonalButton({ choosing = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(tafsir.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(tafsir.author, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("تغيير"); Icon(Ico.Down, null, Modifier.padding(start = 4.dp).size(20.dp))
                    }
                }
                when (val f = found) {
                    Found.Loading -> item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() } }
                    Found.Nothing -> item { Empty(Ico.Info, if (surah > tafsir.lastSurah) "المتاح من هذا التفسير لا يشمل هذه السورة. اختر تفسيراً آخر." else "لم يرد في هذا التفسير كلام مستقل على هذه الآية. اختر تفسيراً آخر.") }
                    is Found.Failed -> item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(f.text, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                            Button({ attempt++ }) { Text("إعادة المحاولة") }
                            val offline = app.tafsir.of("ar-tafsir-muyassar")
                            OutlinedButton({ slug = offline.slug }) { Text("فتح ${offline.title} المحفوظ") }
                        }
                    }
                    is Found.Here -> {
                        val p = f.passage
                        if (p.to > p.from) item(key = "range") { Text("هذا التفسير للآيات من ${p.from} إلى ${p.to} معاً".local(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                        itemsIndexed(p.parts) { i, t ->
                            Text(styled(t, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.tertiaryContainer, speaking?.takeIf { it.para == i }), Modifier.fillMaxWidth(), style = tafsirStyle(set.tafsirFont), color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Justify)
                        }
                        item { Muted(listOf("${tafsir.title}، ${tafsir.author}", tafsir.note).filter { it.isNotEmpty() }.joinToString(". ")) }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (speaking != null) SpeechControls(go, "التفسير")
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    IconButton({ app.edit { it.copy(tafsirFont = (it.tafsirFont - 2).coerceAtLeast(14f)) } }) { Icon(Ico.Minus, "تصغير خط التفسير") }
                    IconButton({ app.edit { it.copy(tafsirFont = (it.tafsirFont + 2).coerceAtMost(40f)) } }) { Icon(Ico.Plus, "تكبير خط التفسير") }
                    val kept = here?.let { h -> favorites.any { it.slug == tafsir.slug && it.surah == surah && it.ayah == h.passage.from } } == true
                    IconButton({ here?.let { h -> app.scope.launch { TafsirFavorite(tafsir.slug, surah, h.passage.from).let { if (kept) app.shelf.dao.delete(it) else app.shelf.dao.save(it) } } } }, enabled = here != null) { Icon(if (kept) Ico.FavoriteOn else Ico.Favorite, if (kept) "إزالة التفسير من المفضلة" else "حفظ التفسير في المفضلة", tint = MaterialTheme.colorScheme.tertiary) }
                    fun quote(p: Passage) = "﴿$text﴾\n[${info.name}: $ayah]\n\n${p.whole}\n\n${tafsir.title}، ${tafsir.author}"
                    IconButton({ here?.let { copyText(context, quote(it.passage)) } }, enabled = here != null) { Icon(Ico.Copy, "نسخ التفسير") }
                    IconButton({ here?.let { shareText(context, quote(it.passage).take(100_000)) } }, enabled = here != null) { Icon(Ico.Share, "مشاركة التفسير") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ move(-1) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = surah > 1 || (here?.passage?.from ?: ayah) > 1, contentPadding = PaddingValues(6.dp)) { Text("السابقة") }
                    Button({
                        if (speaking != null) app.speaker.toggle()
                        else here?.let { app.speaker.play(TafsirScript(tafsir, surah, info.name, it.passages, it.at)) }
                    }, Modifier.weight(1.6f).heightIn(min = 48.dp), enabled = here != null, contentPadding = PaddingValues(6.dp)) {
                        Icon(if (speaking?.playing == true) Ico.Pause else Ico.Headphones, null, Modifier.size(20.dp)); Text(if (speaking?.playing == true) "إيقاف" else "استمع للتفسير", Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                    OutlinedButton({ move(1) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = surah < 114 || (here?.passage?.to ?: ayah) < info.ayahs, contentPadding = PaddingValues(6.dp)) { Text("التالية") }
                }
            }
        }
    }
    if (choosing) ModalBottomSheet({ choosing = false }, containerColor = MaterialTheme.colorScheme.background) {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { Text("اختر التفسير", style = MaterialTheme.typography.titleLarge) }
            item { Muted("ما لم يُنزَّل بعد يُجلب من الإنترنت سورةً سورة عند فتحه، ثم يبقى محفوظاً.") }
            items(app.tafsir.all, key = { it.slug }) { t -> ChoiceRow(t.full, t.slug == tafsir.slug, { if (t.bundled) Muted("بلا إنترنت") }) { slug = t.slug; choosing = false } }
            item { TextButton({ choosing = false; dismiss(); go("tafsirs") }) { Text("تنزيل التفاسير واختيار الافتراضي") } }
        }
    }
}

/** The default tafsir, and which ones are kept on the phone. */
@Composable
fun TafsirsScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    val transfers by app.tafsir.transfers.collectAsState()
    val version by app.tafsir.version.collectAsState()
    val saved by produceState(emptyMap<String, Int>(), version, transfers) { value = withContext(Dispatchers.IO) { app.tafsir.all.associate { it.slug to app.tafsir.saved(it) } } }
    var asking by remember { mutableStateOf<TafsirBook?>(null) }
    Page("التفاسير", back) {
        item { Muted("${app.tafsir.all.size} تفسيراً مجانياً. المس أي آية في المصحف لقراءة تفسيرها. التفسير المختار هنا هو الذي يُفتح أولاً.".local()) }
        items(app.tafsir.all, key = { it.slug }) { t ->
            val move = transfers[t.slug]
            val have = saved[t.slug] ?: 0
            Panel {
                ChoiceRow(t.title, set.tafsir == t.slug) { app.edit { it.copy(tafsir = t.slug) } }
                Muted((t.author + if (t.died > 0) "، ت ${t.died} هـ" else "").local())
                if (t.note.isNotEmpty()) Muted(t.note)
                if (t.ayahs < 6236) Muted("فيه كلام على ${t.ayahs} آية من 6236.".local())
                when {
                    t.bundled -> Muted("محفوظ في التطبيق، يعمل بلا إنترنت")
                    move?.state == Move.RUNNING -> {
                        LinearProgressIndicator({ move.part }, Modifier.fillMaxWidth(), drawStopIndicator = {})
                        Row(verticalAlignment = Alignment.CenterVertically) { Muted("نزلت ${move.got} سورة من ${move.whole}".local(), Modifier.weight(1f)); TextButton({ app.tafsir.pause(t.slug) }) { Text("إيقاف مؤقت") } }
                    }
                    have >= t.lastSurah -> Row(verticalAlignment = Alignment.CenterVertically) { Icon(Ico.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary); Text("محفوظ كاملاً", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium); TextButton({ asking = t }) { Text("حذف") } }
                    else -> {
                        if (move?.error?.isNotEmpty() == true) Text(move.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalButton({ app.tafsir.download(t) }) { Icon(Ico.Download, null, Modifier.size(18.dp)); Text((if (have > 0) "إكمال التنزيل" else "تنزيل، ${megabytes(t.kb * 1024L)}").local(), Modifier.padding(start = 8.dp)) }
                            if (have > 0) { Muted("$have سورة".local(), Modifier.weight(1f).padding(horizontal = 10.dp)); TextButton({ asking = t }) { Text("حذف") } }
                        }
                    }
                }
            }
        }
        item { Muted("النصوص من مشروع tafsir_api المفتوح، وقد طُوبق ترقيم الآيات في كل تفسير على المصحف آيةً آية.") }
    }
    asking?.let { t -> Confirm("حذف ${t.title} من الهاتف؟", "يمكنك تنزيله مرة أخرى مجاناً.", "حذف", { asking = null }) { app.tafsir.delete(t) } }
}

fun megabytes(bytes: Long): String = if (bytes < 1_000_000) "${(bytes / 1000).coerceAtLeast(1)} كيلوبايت" else "%.1f ميغابايت".format(java.util.Locale.US, bytes / 1_000_000.0)

/** Passages of tafsir the reader kept. */
@Composable
fun TafsirFavoritesScreen(go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val list by remember { app.shelf.dao.tafsirFavorites() }.collectAsState(emptyList())
    Page("التفسير المحفوظ", back) {
        if (list.isEmpty()) item { Empty(Ico.Favorite, "المس أي آية في المصحف، ثم احفظ تفسيرها بالنجمة ليظهر هنا.") }
        items(list, key = { "${it.slug}/${it.surah}/${it.ayah}" }) { f ->
            NavRow(Ico.FavoriteOn, "سورة ${app.content.surahs[f.surah - 1].name}، الآية ${f.ayah}".local(), app.tafsir.of(f.slug).full) { go("surah/${f.surah}/${f.ayah}?t=${f.slug}") }
        }
    }
}
