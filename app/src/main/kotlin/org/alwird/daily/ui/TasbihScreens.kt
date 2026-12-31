package org.alwird.daily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.alwird.daily.counter.KnownPhrases
import org.alwird.daily.counter.Recorder
import org.alwird.daily.data.Dhikr
import org.alwird.daily.data.Wird
import org.alwird.daily.data.WirdDb
import org.alwird.daily.data.WirdItem
import org.alwird.daily.wird
import org.alwird.engine.ArabicText
import org.alwird.engine.DhikrListener
import org.alwird.engine.ListenerConfig
import java.time.LocalDate

@Composable
fun TasbihScreen(go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val list by remember { app.dao.dhikrs() }.collectAsState(null)
    val wirds by remember { app.dao.wirds() }.collectAsState(emptyList())
    val counts by remember { app.dao.day(LocalDate.now().toString()) }.collectAsState(emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    val shown = (list ?: emptyList()).filter { query.isBlank() || ArabicText.searchKey(it.text).contains(ArabicText.searchKey(query)) }
    val scope = rememberCoroutineScope()

    Page("المسبحة الذكية", actions = { IconButton({ go("voice") }) { Icon(Ico.Palette, "إعدادات المسبحة الصوتية") } }) {
        item { Muted("اختر الذكر، ثم اضغط بدء الاستماع وردّده بصوتك. يمكنك العدّ باللمس أيضاً.") }
        if (wirds.isNotEmpty() && query.isBlank()) {
            item { SectionTitle("أورادي") }
            items(wirds, key = { "w${it.id}" }) { w ->
                Panel(onClick = { app.edit { it.copy(activeWird = w.id) }; app.session.open(0, w.id); go("counter") }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBadge(Ico.List, MaterialTheme.colorScheme.tertiary)
                        Text(w.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        IconButton({ go("wird/${w.id}") }) { Icon(Ico.Edit, "تعديل ${w.name}") }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionTitle("الأذكار") }
                TextButton({ go("wird/0") }) { Text("وِرد جديد") }
                TextButton({ go("dhikr/0") }) { Icon(Ico.Plus, null, Modifier.size(18.dp)); Text("ذكر جديد", Modifier.padding(start = 4.dp)) }
            }
        }
        item { SearchField(query, "ابحث في أذكارك") { query = it } }
        if (list != null && shown.isEmpty()) item { Empty(Ico.Search, "لا يوجد ذكر بهذا النص. يمكنك إضافته بالكتابة أو بصوتك.") }
        items(shown, key = { it.id }) { d ->
            val today = counts.filter { it.dhikrId == d.id }.sumOf { it.count }
            Panel(onClick = { app.session.open(d.id, 0); go("counter") }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(Ico.dhikr[d.icon.coerceIn(0, 5)], DhikrColors[d.color.coerceIn(0, 5)])
                    Column(Modifier.weight(1f)) {
                        Text(d.text, style = dhikrStyle(20), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Muted("الهدف ${d.goal}${if (today > 0) "، اليوم $today" else ""}".local())
                    }
                    IconButton({ scope.launch { app.dao.save(d.copy(favorite = !d.favorite)) } }) {
                        Icon(if (d.favorite) Ico.FavoriteOn else Ico.Favorite, if (d.favorite) "إزالة من المفضلة" else "إضافة إلى المفضلة", tint = if (d.favorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline)
                    }
                    IconButton({ go("dhikr/${d.id}") }) { Icon(Ico.Edit, "تعديل", tint = MaterialTheme.colorScheme.outline) }
                }
            }
        }
    }
}

@Composable
fun SearchField(value: String, hint: String, change: (String) -> Unit) = OutlinedTextField(
    value, change, Modifier.fillMaxWidth(), placeholder = { Text(hint) }, singleLine = true, shape = MaterialTheme.shapes.large,
    leadingIcon = { Icon(Ico.Search, null) },
    trailingIcon = { if (value.isNotEmpty()) TextButton({ change("") }) { Text("مسح") } },
)

@Composable
fun NumberField(value: Int, label: String, modifier: Modifier = Modifier, max: Int = 1_000_000, change: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value == 0) "" else value.toString()) }
    OutlinedTextField(
        text, { t ->
            val clean = t.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.filter { it in '0'..'9' }.joinToString("").take(7)
            text = clean; change((clean.toIntOrNull() ?: 0).coerceAtMost(max))
        }, modifier, label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = text.isEmpty(), shape = MaterialTheme.shapes.medium,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DhikrEditScreen(id: Long, back: () -> Unit) {
    val app = LocalContext.current.wird
    val scope = rememberCoroutineScope()
    var base by remember { mutableStateOf(Dhikr(text = "")) }
    var text by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableIntStateOf(100) }
    var color by rememberSaveable { mutableIntStateOf(0) }
    var icon by rememberSaveable { mutableIntStateOf(0) }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val all by remember { app.dao.dhikrs() }.collectAsState(emptyList())
    LaunchedEffect(id) {
        if (id != 0L) app.dao.dhikr(id)?.let { d -> base = d; if (!loaded) { text = d.text; goal = d.goal; color = d.color; icon = d.icon } }
        loaded = true
    }
    val valid = ArabicText.normalize(text).replace(" ", "").length >= 2
    Page(if (id == 0L) "ذكر جديد" else "تعديل الذكر", back, actions = {
        if (id != 0L) IconButton({ asking = true }) { Icon(Ico.Delete, "حذف الذكر") }
    }) {
        item {
            OutlinedTextField(text, { text = it.take(600) }, Modifier.fillMaxWidth(), label = { Text("نص الذكر") }, minLines = 2, textStyle = dhikrStyle(22), shape = MaterialTheme.shapes.medium,
                supportingText = { Text(if (text.isNotEmpty() && !valid) "اكتب النص بحروف عربية ليتعرف عليه المحرك." else "التشكيل اختياري ولا يؤثر في التعرف.") })
        }
        item { Dictation { text = it } }
        item { NumberField(goal, "الهدف اليومي (عدد التكرارات)", Modifier.fillMaxWidth()) { goal = it } }
        item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (n in listOf(33, 100, 300, 500, 1000)) FilterChip(goal == n, { goal = n }, { Text(n.local()) }) } }
        item { Muted("هذه أعداد تختارها لنفسك، وليست أعداداً مأثورة ما لم يرد بها دليل.") }
        item { SectionTitle("اللون والأيقونة") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DhikrColors.forEachIndexed { i, c ->
                    Box(Modifier.size(48.dp).clip(CircleShape).background(c).border(if (i == color) 3.dp else 0.dp, if (i == color) MaterialTheme.colorScheme.onBackground else c, CircleShape)
                        .clickable { color = i }.semantics { contentDescription = "لون ${i + 1}"; selected = i == color }, Alignment.Center) { if (i == color) Icon(Ico.Check, null, tint = androidx.compose.ui.graphics.Color.White) }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Ico.dhikr.forEachIndexed { i, v ->
                    Box(Modifier.clip(CircleShape).border(2.dp, if (i == icon) DhikrColors[color] else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable { icon = i }.semantics { contentDescription = "أيقونة ${i + 1}"; selected = i == icon }) { IconBadge(v, DhikrColors[color], 48) }
                }
            }
        }
        if (id != 0L && all.size > 1) item {
            val order = all.sortedWith(compareBy({ it.position }, { it.id }))
            val at = order.indexOfFirst { it.id == id }
            fun move(by: Int) = scope.launch { val l = order.toMutableList(); val x = l.removeAt(at); l.add(at + by, x); app.dao.updateAll(l.mapIndexed { i, d -> d.copy(position = i) }) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("الترتيب في القائمة: ${at + 1}".local(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                IconButton({ move(-1) }, enabled = at > 0) { Icon(Ico.Up, "إلى أعلى") }
                IconButton({ move(1) }, enabled = at in 0 until order.lastIndex) { Icon(Ico.Down, "إلى أسفل") }
            }
        }
        item {
            Button({
                scope.launch {
                    val fresh = if (id != 0L) app.dao.dhikr(id) ?: base else base.copy(position = (all.maxOfOrNull { it.position } ?: 0) + 1)
                    app.dao.save(fresh.copy(text = text.trim(), goal = goal, color = color, icon = icon)); back()
                }
            }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = valid && goal > 0) { Text("حفظ الذكر") }
        }
    }
    if (asking) Confirm("حذف الذكر؟", "سيُحذف من قائمتك ومن الأوراد التي تحتويه. يبقى ما أنجزته في السجل.", "حذف", { asking = false }) { scope.launch { app.dao.delete(base); back() } }
}

/** Records a phrase, turns it into letters on the device and suggests the closest known dhikr for review. */
@Composable
private fun Dictation(use: (String) -> Unit) {
    val app = LocalContext.current.wird
    val scope = rememberCoroutineScope()
    val recorder = remember { Recorder() }
    val level by recorder.level.collectAsState()
    var phase by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<String>()) }
    val start = rememberMicGate({ phase = "denied" }) {
        phase = "rec"; results = emptyList()
        scope.launch {
            val pcm = recorder.record(30)
            phase = "work"
            val found = withContext(Dispatchers.Default) {
                if (pcm == null) return@withContext null
                val listener = DhikrListener(app.model.get(), ListenerConfig("الله"))
                listener.accept(pcm); listener.finish()
                val heard = listener.heard
                if (heard.length < 3) return@withContext emptyList<String>()
                val library = app.content.library.flatMap { g -> g.items }.map { it.text }.filter { it.length < 260 && '﴿' !in it }
                val close = (WirdDb.starters + KnownPhrases.all + library).distinctBy { ArabicText.searchKey(it) }
                    .map { it to ArabicText.similarity(it, heard) }.filter { it.second > .55f }.sortedByDescending { it.second }.take(4).map { it.first }
                close + heard
            }
            results = found ?: emptyList()
            phase = if (found == null) "busy" else if (found.isEmpty()) "none" else "done"
        }
    }
    Panel(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("أو سجّله بصوتك", style = MaterialTheme.typography.titleSmall)
                Muted(when (phase) {
                    "rec" -> "قل الذكر مرة واحدة ثم اضغط إيقاف. مستوى الصوت ${(level * 100).toInt()}٪".local()
                    "work" -> "يحوّل الصوت إلى نص على هاتفك…"
                    "done" -> "اختر النص الأقرب ثم راجعه وصحّحه."
                    "none" -> "لم أسمع كلاماً واضحاً. اقترب من الميكروفون وأعد المحاولة."
                    "busy" -> "الميكروفون مشغول الآن. أوقف جلسة الاستماع ثم أعد المحاولة."
                    "denied" -> "يلزم إذن الميكروفون لهذه الطريقة."
                    else -> "يتحول إلى نص على هاتفك دون إنترنت."
                })
            }
            if (phase == "rec") Button({ recorder.stop() }) { Text("إيقاف") }
            else FilledTonalButton(start, enabled = phase != "work") { Icon(Ico.Mic, null, Modifier.size(18.dp)); Text("تسجيل", Modifier.padding(start = 6.dp)) }
        }
        results.forEachIndexed { i, r ->
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { use(r) }.background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp)) {
                Text(r, style = dhikrStyle(19)); Muted(if (i == results.lastIndex) "كما سمعه المحرك" else "من الأذكار المعروفة")
            }
        }
    }
}

@Composable
fun WirdEditScreen(id: Long, back: () -> Unit) {
    val app = LocalContext.current.wird
    val scope = rememberCoroutineScope()
    var base by remember { mutableStateOf(Wird(name = "")) }
    var name by rememberSaveable { mutableStateOf("") }
    var auto by rememberSaveable { mutableStateOf(true) }
    val items = remember { mutableStateListOf<WirdItem>() }
    val all by remember { app.dao.dhikrs() }.collectAsState(emptyList())
    var picking by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    LaunchedEffect(id) { if (id != 0L) app.dao.wird(id)?.let { base = it; name = it.name; auto = it.autoAdvance; items.clear(); items += app.dao.items(id) } }

    Page(if (id == 0L) "وِرد جديد" else "تعديل الوِرد", back, actions = { if (id != 0L) IconButton({ asking = true }) { Icon(Ico.Delete, "حذف الوِرد") } }) {
        item { OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("اسم الوِرد") }, singleLine = true, shape = MaterialTheme.shapes.medium) }
        item { Panel { SwitchRow("الانتقال التلقائي", auto, "ينتقل إلى الذكر التالي عند إتمام الهدف.") { auto = it } } }
        item { SectionTitle("الأذكار") }
        if (items.isEmpty()) item { Muted("أضف الأذكار التي يتكون منها وِردك.") }
        itemsIndexed(items) { i, item ->
            val d = all.firstOrNull { it.id == item.dhikrId }
            Panel {
                Text(d?.text ?: "", style = dhikrStyle(20), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumberField(item.target, "العدد", Modifier.width(130.dp)) { items[i] = items[i].copy(target = it) }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                        IconButton({ items.add(i - 1, items.removeAt(i)) }, enabled = i > 0) { Icon(Ico.Up, "إلى أعلى") }
                        IconButton({ items.add(i + 1, items.removeAt(i)) }, enabled = i < items.lastIndex) { Icon(Ico.Down, "إلى أسفل") }
                        IconButton({ items.removeAt(i) }) { Icon(Ico.Delete, "إزالة من الوِرد") }
                    }
                }
            }
        }
        item { FilledTonalButton({ picking = true }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Icon(Ico.Plus, null, Modifier.size(18.dp)); Text("إضافة ذكر", Modifier.padding(start = 8.dp)) } }
        item { Muted("الأعداد من اختيارك، ولا تُنسب إلى السنة إلا بدليل.") }
        item {
            Button({ scope.launch { val saved = app.dao.saveWird(base.copy(name = name.trim(), autoAdvance = auto), items.toList()); app.edit { it.copy(activeWird = saved) }; back() } },
                Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = name.isNotBlank() && items.isNotEmpty() && items.all { it.target > 0 }) { Text("حفظ الوِرد") }
        }
    }
    if (picking) AlertDialog({ picking = false }, title = { Text("اختر ذكراً") }, confirmButton = { TextButton({ picking = false }) { Text("إغلاق") } }, text = {
        androidx.compose.foundation.lazy.LazyColumn {
            items(all.filter { d -> items.none { it.dhikrId == d.id } }, key = { it.id }) { d ->
                Text(d.text, Modifier.fillMaxWidth().clickable { items += WirdItem(wirdId = id, dhikrId = d.id, target = d.goal, position = items.size); picking = false }.padding(vertical = 8.dp), style = dhikrStyle(19))
            }
        }
    })
    if (asking) Confirm("حذف الوِرد؟", "تبقى الأذكار نفسها وسجل ما أنجزته.", "حذف", { asking = false }) { scope.launch { app.dao.delete(base); back() } }
}
