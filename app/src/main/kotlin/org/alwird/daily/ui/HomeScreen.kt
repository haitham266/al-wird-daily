package org.alwird.daily.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.alwird.daily.R
import org.alwird.daily.data.HomeCard
import org.alwird.daily.data.Prayer
import org.alwird.daily.data.PrayerTime
import org.alwird.daily.wird
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The current moment, refreshed on every full minute, so dates and prayers never go stale. */
@Composable
fun rememberNow(): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000 - System.currentTimeMillis() % 60_000 + 50); now = Instant.now() } }
    return now
}

@Composable
fun clock(at: Instant): String {
    val t = at.plusSeconds(30).atZone(ZoneId.systemDefault())
    val h = t.hour % 12
    return "${if (h == 0) 12 else h}:${t.minute.toString().padStart(2, '0')}".local()
}

@Composable
fun HomeScreen(go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    val now = rememberNow()
    val zone = ZoneId.systemDefault()
    val today = now.atZone(zone).toLocalDate()

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Header(today, now, zone) }
        items(set.cardOrder.filter { it !in set.hiddenCards }, key = { it.name }) { card ->
            Box(Modifier.widthIn(max = 720.dp).padding(horizontal = 16.dp)) {
                when (card) {
                    HomeCard.PRAYER -> PrayerCard(today, now, zone) { go("prayer") }
                    HomeCard.WIRD -> WirdCard(today, go)
                    HomeCard.LIBRARY -> LibraryCard(today, go)
                    HomeCard.RESUME -> ResumeCard(go)
                    HomeCard.SHORTCUTS -> Shortcuts(go)
                    HomeCard.QURAN -> QuranCard(go)
                    HomeCard.STATS -> StatsCard(today, go)
                }
            }
        }
        item { TextButton({ go("cards") }) { Icon(Ico.Edit, null, Modifier.size(18.dp)); Text("ترتيب بطاقات الرئيسية", Modifier.padding(start = 8.dp)) } }
    }
}

@Composable
private fun Header(today: LocalDate, now: Instant, zone: ZoneId) {
    val set = LocalSettings.current
    val next = remember(now, set) { Prayer.next(now, zone, set) }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).background(Emerald)) {
        StarLattice(Modifier.matchParentSize(), Gold.copy(alpha = .13f))
        Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp).widthIn(max = 720.dp).align(Alignment.TopCenter)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(56.dp))
                Text("الوِرد اليومي", Modifier.padding(start = 6.dp).semantics { heading() }, color = Ivory, style = dhikrStyle(26).copy(fontWeight = FontWeight.Bold))
            }
            Text(Prayer.hijri(today, set.hijriShift).local(), color = Ivory, style = MaterialTheme.typography.titleMedium)
            Text(Prayer.gregorian(today).local(), color = Ivory.copy(alpha = .82f), style = MaterialTheme.typography.bodyMedium)
            if (next != null) Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("الصلاة القادمة", color = Gold, style = MaterialTheme.typography.labelLarge)
                    Text("${next.name}  ${clock(next.at)}", color = Ivory, style = MaterialTheme.typography.headlineMedium)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("المتبقي", color = Gold, style = MaterialTheme.typography.labelLarge)
                    val left = Duration.between(now, next.at).toMinutes().toInt() + 1
                    Text((if (left >= 60) "${left / 60} س ${left % 60} د" else "$left دقيقة").local(), color = Ivory, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrayerCard(today: LocalDate, now: Instant, zone: ZoneId, open: () -> Unit) {
    val set = LocalSettings.current
    val times: List<PrayerTime> = remember(today, set) { Prayer.times(today, set) }
    val next = remember(now, set) { Prayer.next(now, zone, set) }
    Panel(onClick = open) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("مواقيت الصلاة", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (set.placeName.isNotEmpty()) Muted(set.placeName)
        }
        if (times.isEmpty()) {
            Text("اختر مدينتك لتظهر المواقيت.", style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(open) { Icon(Ico.Pin, null, Modifier.size(18.dp)); Text("تحديد المدينة", Modifier.padding(start = 8.dp)) }
        } else FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
            for (t in times) {
                val on = t == next
                Column(
                    Modifier.weight(1f).padding(horizontal = 3.dp).clip(MaterialTheme.shapes.medium)
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val c = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    Text(t.name, color = c, style = MaterialTheme.typography.labelMedium)
                    Text(clock(t.at), color = c, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun WirdCard(today: LocalDate, go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    val wirds by app.dao.wirds().collectAsState(null)
    val items by remember { app.dao.wirdItems() }.collectAsState(emptyList())
    val counts by remember(today) { app.dao.day(today.toString()) }.collectAsState(emptyList())
    val list = wirds ?: return
    val wird = list.firstOrNull { it.id == set.activeWird } ?: list.firstOrNull()
    if (wird == null) {
        Panel(onClick = { go("wird/0") }) { Text("أنشئ وِردك اليومي", style = MaterialTheme.typography.titleMedium); Muted("اختر الأذكار وحدد لكل منها عدداً يناسبك.") }
        return
    }
    val mine = items.filter { it.wirdId == wird.id }
    val done = mine.sumOf { i -> minOf(i.target, counts.firstOrNull { it.wirdId == wird.id && it.dhikrId == i.dhikrId }?.count ?: 0) }
    val total = mine.sumOf { it.target }
    val finished = mine.count { i -> (counts.firstOrNull { it.wirdId == wird.id && it.dhikrId == i.dhikrId }?.count ?: 0) >= i.target }
    val part = if (total == 0) 0f else done.toFloat() / total
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(wird.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text("${(part * 100).toInt()}٪".local(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.tertiary)
        }
        LinearProgressIndicator({ part }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {})
        Text("أنجزت $done من $total، والمتبقي ${total - done}".local(), style = MaterialTheme.typography.bodyMedium)
        Muted("أذكار مكتملة: $finished من ${mine.size}".local())
        Button({ app.session.open(0, wird.id); go("counter") }, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = mine.isNotEmpty()) {
            Icon(Ico.Beads, null, Modifier.size(20.dp))
            Text(if (done == 0) "ابدأ الوِرد" else if (done >= total) "الوِرد مكتمل، تقبّل الله" else "أكمل الوِرد", Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun ResumeCard(go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    val live by app.session.session.collectAsState()
    val list by remember { app.dao.dhikrs() }.collectAsState(emptyList())
    val s = live?.takeIf { !it.finished }
    val dhikr = s?.current?.dhikr ?: list.firstOrNull { it.id == set.lastDhikr } ?: return
    Panel(onClick = { if (s == null) app.session.open(dhikr.id, set.lastWird); go("counter") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Ico.Play, MaterialTheme.colorScheme.tertiary)
            Column(Modifier.weight(1f)) {
                Text(if (s != null) "جلسة مفتوحة الآن" else "استكمل آخر جلسة", style = MaterialTheme.typography.titleMedium)
                Text(dhikr.text, style = dhikrStyle(18), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (s != null) Text(s.current.done.local(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Shortcuts(go: (String) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    for ((icon, title, route) in listOf(Triple(Ico.Sun, "أذكار الصباح", "group/morning"), Triple(Ico.Moon, "أذكار المساء", "group/evening"), Triple(Ico.Mic, "السبحة الصوتية", "tasbih"))) {
        Panel(Modifier.weight(1f), onClick = { go(route) }) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                IconBadge(icon)
                Text(title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2)
            }
        }
    }
}

@Composable
private fun QuranCard(go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    Panel(onClick = { go(if (set.readSurah == 0) "quran" else "surah/${set.readSurah}/${set.readAyah}") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Ico.Book)
            Column(Modifier.weight(1f)) {
                if (set.readSurah == 0) { Text("ابدأ القراءة", style = MaterialTheme.typography.titleMedium); Muted("يُحفظ موضعك تلقائياً أثناء القراءة.") }
                else { Text("متابعة القراءة", style = MaterialTheme.typography.titleMedium); Muted("سورة ${app.content.surahs[set.readSurah - 1].name}، الآية ${set.readAyah}".local()) }
            }
            Icon(Ico.Go, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun StatsCard(today: LocalDate, go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val counts by remember(today) { app.dao.day(today.toString()) }.collectAsState(emptyList())
    val library by remember(today) { app.dao.library(today.toString()) }.collectAsState(emptyList())
    val history by remember { app.dao.history() }.collectAsState(emptyList())
    val total = counts.sumOf { it.count } + library.sumOf { it.count }
    Panel(onClick = { go("stats") }) {
        Text("إحصائيات اليوم", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth()) {
            for ((n, label) in listOf(total to "ذكر اليوم", counts.count { it.count > 0 } to "أذكار متنوعة", streak(history.filter { it.total > 0 }.map { it.day }, today) to "أيام متتالية"))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(n.local(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                    Muted(label)
                }
        }
    }
}

/** Consecutive active days up to today; a day still in progress does not break the run. */
fun streak(days: List<String>, today: LocalDate): Int {
    val set = days.toSet()
    var d = if (today.toString() in set) today else today.minusDays(1)
    var n = 0
    while (d.toString() in set) { n++; d = d.minusDays(1) }
    return n
}

@Composable
fun CardsScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    Page("ترتيب الرئيسية", back) {
        item { Muted("رتّب البطاقات بالأسهم، وأخفِ ما لا تحتاجه.") }
        items(set.cardOrder, key = { it.name }) { card ->
            val i = set.cardOrder.indexOf(card)
            fun move(by: Int) = app.edit { s -> s.copy(cardOrder = s.cardOrder.toMutableList().apply { val at = indexOf(card); val to = at + by; if (to in indices) { removeAt(at); add(to, card) } }) }
            Panel {
                SwitchRow(card.title, card !in set.hiddenCards) { on -> app.edit { it.copy(hiddenCards = if (on) it.hiddenCards - card else it.hiddenCards + card) } }
                Row {
                    IconButton({ move(-1) }, enabled = i > 0) { Icon(Ico.Up, "نقل ${card.title} إلى أعلى") }
                    IconButton({ move(1) }, enabled = i < set.cardOrder.lastIndex) { Icon(Ico.Down, "نقل ${card.title} إلى أسفل") }
                }
            }
        }
    }
}
