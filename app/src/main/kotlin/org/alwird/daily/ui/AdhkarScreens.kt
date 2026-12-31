package org.alwird.daily.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.alwird.daily.data.Dhikr
import org.alwird.daily.data.LibraryCount
import org.alwird.daily.data.LibraryGroup
import org.alwird.daily.data.LibraryItem
import org.alwird.daily.wird
import org.alwird.engine.ArabicText
import java.time.LocalDate

fun copyText(context: Context, text: String) = context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("الوِرد اليومي", text))
fun shareText(context: Context, text: String) = context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

@Composable
private fun library(): List<LibraryGroup>? {
    val content = LocalContext.current.wird.content
    return produceState<List<LibraryGroup>?>(null) { value = content.loadLibrary() }.value
}

private val groupIcons = mapOf("morning" to Ico.Sun, "evening" to Ico.Moon, "sleep" to Ico.Moon, "waking" to Ico.Sun, "home" to Ico.Home, "wudu" to Ico.Drop, "weather" to Ico.Drop, "adhan" to Ico.Bell, "tasbih" to Ico.Beads, "food" to Ico.Leaf, "distress" to Ico.Heart, "illness" to Ico.Heart, "salawat" to Ico.Heart)

@Composable
fun AdhkarScreen(go: (String) -> Unit) {
    val groups = library() ?: return Page("الأذكار") {}
    var query by rememberSaveable { mutableStateOf("") }
    val key = ArabicText.searchKey(query)
    val hits = remember(key) { if (key.length < 2) emptyList() else groups.flatMap { g -> g.chapters.flatMap { c -> c.items.filter { ArabicText.searchKey(it.text).contains(key) || ArabicText.searchKey(c.title).contains(key) }.map { g to it } } }.take(80) }
    Page("الأذكار") {
        item { SearchField(query, "ابحث في الأذكار والأدعية") { query = it } }
        if (key.length >= 2) {
            if (hits.isEmpty()) item { Empty(Ico.Search, "لا توجد نتيجة. جرّب كلمة أقصر.") }
            items(hits, key = { it.second.id }) { (g, item) -> LibraryCard(item, g.title) }
        } else {
            items(groups, key = { it.key }) { g -> NavRow(groupIcons[g.key] ?: Ico.Star, g.title, "${g.items.size} من الأذكار".local()) { go("group/${g.key}") } }
            item { Muted("النصوص والتخريج من كتاب «حصن المسلم» للشيخ سعيد بن علي بن وهف القحطاني.") }
        }
    }
}

@Composable
fun GroupScreen(key: String, back: () -> Unit) {
    val app = LocalContext.current.wird
    val group = library()?.firstOrNull { it.key == key } ?: return Page("الأذكار", back) {}
    val day = LocalDate.now().toString()
    val counts by remember(day) { app.dao.library(day) }.collectAsState(emptyList())
    val done = group.items.count { i -> (counts.firstOrNull { it.itemId == i.id }?.count ?: 0) >= i.count }
    Page(group.title, back) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator({ done.toFloat() / group.items.size }, Modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {})
                Muted("أتممت $done من ${group.items.size} اليوم".local())
            }
        }
        for (c in group.chapters) {
            if (group.chapters.size > 1) item(key = "t" + c.title) { SectionTitle(c.title) }
            items(c.items, key = { it.id }) { LibraryCard(it, null, counts.firstOrNull { n -> n.itemId == it.id }?.count ?: 0, day) }
        }
    }
}

@Composable
private fun LibraryCard(item: LibraryItem, from: String?, done: Int = 0, day: String? = null) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val set = LocalSettings.current
    val scope = rememberCoroutineScope()
    var source by rememberSaveable(item.id) { mutableStateOf(false) }
    var added by rememberSaveable(item.id) { mutableStateOf(false) }
    val full = done >= item.count
    Panel(color = if (day != null && full) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
        if (from != null) Muted(from)
        Text(item.text, style = dhikrStyle(21))
        if (day != null) Button(
            { scope.launch { app.dao.save(LibraryCount(day, item.id, done + 1)); if (done + 1 >= item.count) { if (set.alertGoal && item.count > 1) app.alerts.notify(set) } else if (set.tapFeedback) app.alerts.tick() } },
            Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = !full,
        ) {
            if (full) { Icon(Ico.Check, null, Modifier.size(20.dp)); Text("تم", Modifier.padding(start = 8.dp)) }
            else Text((if (item.count == 1) "قرأته" else "$done من ${item.count}").local(), style = MaterialTheme.typography.titleMedium)
        } else if (item.count > 1) Muted("العدد: ${item.count}".local())
        if (item.reference.isNotBlank() && source) Muted(item.reference)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.reference.isNotBlank()) TextButton({ source = !source }) { Text(if (source) "إخفاء المصدر" else "المصدر") }
            if (item.text.length <= 260) FilledTonalButton({ scope.launch { app.dao.save(Dhikr(text = item.text, goal = item.count, position = 999)); added = true } }, enabled = !added) { Text(if (added) "أُضيف للمسبحة" else "إلى المسبحة", style = MaterialTheme.typography.labelMedium) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                IconButton({ copyText(context, item.text) }) { Icon(Ico.Copy, "نسخ", Modifier.size(20.dp)) }
                IconButton({ shareText(context, "${item.text}\n\n${item.reference}") }) { Icon(Ico.Share, "مشاركة", Modifier.size(20.dp)) }
            }
        }
    }
}
