package org.alwird.daily.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.alwird.daily.recitation.Reciters
import org.alwird.daily.wird

/** The bar above the tabs while something is playing. */
@Composable
fun MiniPlayer(go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val now by app.recitation.now.collectAsState()
    val n = now ?: return
    Surface(color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Row(Modifier.fillMaxWidth().clickable { go("surah/${n.surah}/${n.ayah.coerceAtLeast(1)}") }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(("سورة ${app.content.surahs[n.surah - 1].name}" + if (n.ayah > 0) "، الآية ${n.ayah}" else "").local(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(n.error ?: n.reciter.name, style = MaterialTheme.typography.bodySmall, maxLines = if (n.error != null) 3 else 1, overflow = TextOverflow.Ellipsis, color = if (n.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer)
            }
            IconButton({ app.recitation.step(-1) }) { Icon(Ico.Previous, "السابق") }
            if (n.loading) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
            else IconButton({ app.recitation.toggle() }) { Icon(if (n.playing) Ico.Pause else Ico.Play, if (n.playing) "إيقاف مؤقت" else "تشغيل") }
            IconButton({ app.recitation.step(1) }) { Icon(Ico.Next, "التالي") }
            IconButton({ app.recitation.stop() }) { Icon(Ico.Close, "إغلاق المشغّل") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecitationScreen(opened: Int, back: () -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    val reciter = Reciters.of(set.reciter)
    var surah by remember { mutableStateOf(opened) }
    val s = app.content.surahs[surah - 1]
    val version by app.downloads.version.collectAsState()
    val progress by app.downloads.progress.collectAsState()
    val saved by produceState(false, reciter, surah, version) { value = withContext(Dispatchers.IO) { app.downloads.has(reciter, surah) } }
    val bytes by produceState(0L, version) { value = withContext(Dispatchers.IO) { app.downloads.bytes() } }
    val available = remember(reciter, surah, version) { app.downloads.available(reciter, surah) }
    var failed by remember(reciter, surah) { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) app.scope.launch { failed = !app.downloads.add(reciter, surah, uri) } }
    var asking by remember { mutableStateOf(false) }
    Page("التلاوة الصوتية", back) {
        item { Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton({ surah-- }, enabled = surah > 1) { Icon(Ico.Previous, "السورة السابقة") }
                Text("سورة ${s.name}", Modifier.weight(1f), style = dhikrStyle(24), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                FilledTonalIconButton({ surah++ }, enabled = surah < 114) { Icon(Ico.Next, "السورة التالية") }
            }
            Button({ app.recitation.play(surah) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = available) { Icon(Ico.Play, null, Modifier.size(20.dp)); Text("استماع", Modifier.padding(start = 8.dp)) }
            val p = progress["${reciter.id}/$surah"]
            when {
                !available && !reciter.own -> Muted("هذه السورة غير متوفرة لهذا القارئ.")
                reciter.own && !available -> {
                    FilledTonalButton({ pick.launch(arrayOf("audio/*")) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Icon(Ico.Plus, null, Modifier.size(20.dp)); Text("إضافة ملف السورة من هاتفك", Modifier.padding(start = 8.dp)) }
                    Muted(if (failed) "تعذر نسخ الملف. جرّب ملفاً آخر." else "اختر ملفاً صوتياً لهذه السورة، ويبقى محفوظاً في التطبيق.")
                }
                saved -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ico.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("محفوظة، تعمل بلا إنترنت", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    TextButton({ app.downloads.delete(reciter, surah) }) { Text("حذف") }
                }
                p != null && p >= 0 -> {
                    LinearProgressIndicator({ p }, Modifier.fillMaxWidth(), drawStopIndicator = {})
                    Row(verticalAlignment = Alignment.CenterVertically) { Muted("يُنزّل ${(p * 100).toInt()}٪، أبقِ التطبيق مفتوحاً".local(), Modifier.weight(1f)); TextButton({ app.downloads.cancel(reciter, surah) }) { Text("إلغاء") } }
                }
                else -> {
                    FilledTonalButton({ app.downloads.start(reciter, surah) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Icon(Ico.Download, null, Modifier.size(20.dp)); Text("تنزيل للاستماع بلا إنترنت", Modifier.padding(start = 8.dp)) }
                    if (p != null) Text("توقف التنزيل. تأكد من الإنترنت والمساحة ثم أعد المحاولة، وسيكمل من حيث وقف.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        } }
        item { Panel {
            Text("القارئ", style = MaterialTheme.typography.titleMedium)
            for (r in Reciters.all) {
                ChoiceRow(r.name, r == reciter) {
                    app.edit { it.copy(reciter = r.id) }
                    app.recitation.now.value?.takeIf { it.playing }?.let { app.recitation.play(it.surah, it.ayah.coerceAtLeast(1), r) }
                }
                val notes = listOfNotNull(r.note, if (r.follows || r.own) null else "سور كاملة بلا تظليل")
                if (notes.isNotEmpty()) Muted(notes.joinToString("، ").local(), Modifier.padding(start = 42.dp, bottom = 4.dp))
            }
        } }
        item { Panel {
            Text("تكرار كل آية", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (n in listOf(1, 2, 3, 5, 10)) FilterChip(set.ayahRepeat == n, { app.edit { it.copy(ayahRepeat = n) } }, { Text((if (n == 1) "بلا تكرار" else "$n").local()) }, enabled = reciter.follows) }
            Muted("يسري التغيير عند التشغيل التالي.")
            SwitchRow("متابعة السورة التالية", set.nextSurah) { v -> app.edit { it.copy(nextSurah = v) } }
        } }
        if (bytes > 0) item { Row(verticalAlignment = Alignment.CenterVertically) { Muted("التلاوات المحفوظة: ${(bytes / 1048576).coerceAtLeast(1)} ميغابايت".local(), Modifier.weight(1f)); TextButton({ asking = true }) { Text("حذف الكل") } } }
        item { Muted("تُشغَّل التلاوات من EveryAyah.com وMP3Quran.net وWay2Quran.com مباشرة. نص المصحف المعروض برواية حفص، فيختلف في مواضع عن قرّاء رواية ورش.") }
    }
    if (asking) Confirm("حذف كل التلاوات المحفوظة؟", "يمكنك تنزيلها مرة أخرى لاحقاً.", "حذف", { asking = false }) { app.downloads.deleteAll() }
}
