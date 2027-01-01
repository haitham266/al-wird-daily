package org.alwird.daily.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.alwird.daily.BuildConfig
import org.alwird.daily.R
import org.alwird.daily.counter.Recorder
import org.alwird.daily.counter.Reminders
import org.alwird.daily.data.AlertMode
import org.alwird.daily.data.Buzz
import org.alwird.daily.data.DayCount
import org.alwird.daily.data.Prayer
import org.alwird.daily.data.Reminder
import org.alwird.daily.data.ThemeMode
import org.alwird.daily.data.Tone
import org.alwird.daily.wird
import org.alwird.engine.Calibration
import org.alwird.engine.CalibrationResult
import org.alwird.engine.ListenerConfig
import java.time.LocalDate

@Composable
fun MoreScreen(go: (String) -> Unit) = Page("المزيد") {
    item { NavRow(Ico.Chart, "الإحصائيات والسجل", "تقدّمك في الأيام السابقة") { go("stats") } }
    item { SectionTitle("المكتبة") }
    item { NavRow(Ico.Library, "المكتبة الإسلامية", "كتب كاملة للقراءة والاستماع") { go("library") } }
    item { NavRow(Ico.Book, "التفاسير", "التفسير الافتراضي والتنزيل") { go("tafsirs") } }
    item { NavRow(Ico.Headphones, "القراءة الصوتية", "الصوت والسرعة ومحرك النطق") { go("speech") } }
    item { SectionTitle("الإعدادات") }
    item { NavRow(Ico.Mic, "المسبحة الصوتية", "الحساسية ومعايرة صوتك") { go("voice") } }
    item { NavRow(Ico.Bell, "التنبيهات والاهتزاز", "النغمة ونمط الاهتزاز ومتى تُنبَّه") { go("alerts") } }
    item { NavRow(Ico.Moon, "التذكيرات اليومية", "أوقات تختارها لوِردك") { go("reminders") } }
    item { NavRow(Ico.Pin, "المدينة ومواقيت الصلاة", "المدينة وطريقة الحساب والتاريخ الهجري") { go("prayer") } }
    item { NavRow(Ico.Palette, "المظهر والخط", "الوضع الليلي وحجم الخط والحركة") { go("display") } }
    item { NavRow(Ico.Home, "ترتيب الرئيسية", "أظهر ما تحتاجه فقط") { go("cards") } }
    item { SectionTitle("عن التطبيق") }
    item { NavRow(Ico.Info, "الخصوصية والمصادر", "لا إعلانات ولا حسابات ولا جمع بيانات") { go("sources") } }
    item { Dedication() }
}

const val WHATSAPP_NUMBER = "967775130005"
const val WHATSAPP_SHOWN = "00967 775 130 005"

/** The closing card of the app: who it is from, for whom, and how to reach him. */
@Composable
fun Dedication() {
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(28.dp)).background(Emerald).testTag("dedication")) {
        StarLattice(Modifier.matchParentSize(), Gold.copy(alpha = .12f))
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(92.dp))
            Text("هذا البرنامج مجاني لوجه الله تعالى", color = Ivory, style = dhikrStyle(25).copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
            Text("من هيثم العريفي", color = Gold, style = dhikrStyle(23).copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
            Text("نسألكم الدعاء بظهر الغيب", color = Ivory.copy(alpha = .85f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            HorizontalDivider(Modifier.widthIn(max = 120.dp).padding(vertical = 8.dp), color = Gold.copy(alpha = .5f))
            Text("للتواصل والاقتراحات عبر واتساب", color = Ivory.copy(alpha = .85f), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(WHATSAPP_SHOWN, color = Ivory, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            }
            Button({ openWhatsApp(context) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(Gold, Color(0xFF2B2006))) {
                Icon(Ico.Chat, null, Modifier.size(22.dp)); Text("مراسلة هيثم على واتساب", Modifier.padding(start = 8.dp))
            }
            OutlinedButton({ copyText(context, "+$WHATSAPP_NUMBER"); if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "نُسخ الرقم", Toast.LENGTH_SHORT).show() }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Gold.copy(alpha = .6f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Ivory)) {
                Icon(Ico.Copy, null, Modifier.size(18.dp)); Text("نسخ الرقم", Modifier.padding(start = 8.dp))
            }
            Text("الإصدار ${BuildConfig.VERSION_NAME}", color = Ivory.copy(alpha = .7f), style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun openWhatsApp(context: Context) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, "https://wa.me/$WHATSAPP_NUMBER".toUri())) }
    catch (e: ActivityNotFoundException) { copyText(context, "+$WHATSAPP_NUMBER"); Toast.makeText(context, "لم أجد واتساب، نُسخ الرقم بدلاً من ذلك", Toast.LENGTH_LONG).show() }
}

@Composable
fun SourcesScreen(back: () -> Unit) = Page("الخصوصية والمصادر", back) {
    item { Panel {
        Text("خصوصيتك", style = MaterialTheme.typography.titleMedium)
        Text("لا يغادر صوتك ولا سجلك هاتفك. يُحلَّل الصوت لحظياً في الذاكرة ولا يُسجَّل ولا يُحفظ، ولا يعمل الميكروفون إلا في جلسة تبدؤها بنفسك ويظهر معها إشعار دائم.\n\nيُستخدم الإنترنت حين تطلب أنت شيئاً: تشغيل تلاوة أو تنزيلها، أو تنزيل كتاب، أو فتح تفسير غير محفوظ، أو تحديث الفهرس. يتصل هاتفك حينها بالمصدر مباشرة (everyayah.com أو mp3quran.net أو way2quran.com للتلاوة، وgithubusercontent.com أو jsdelivr.net للكتب والتفاسير)، فيرى المصدر عنوان اتصالك واسم الملف كأي موقع تزوره.\n\nموضع قراءتك وعلاماتك وملاحظاتك وإحصائياتك تبقى على هاتفك. والقراءة الصوتية يقوم بها محرك النطق الذي في هاتفك، وبعض أصواته يرسل النص إلى صاحب المحرك إن اخترت صوتاً مكتوباً بجانبه «يحتاج إنترنت».", style = MaterialTheme.typography.bodyMedium)
        Text("مجاني بالكامل: بلا إعلانات ولا اشتراكات ولا مشتريات ولا حساب.", style = MaterialTheme.typography.bodyMedium)
    } }
    item { SectionTitle("المصادر والتراخيص") }
    for ((t, d) in listOf(
        "نص القرآن الكريم" to "مشروع تنزيل (tanzil.net)، رخصة CC BY 3.0، منقول كما هو دون تغيير.",
        "الأذكار وتخريجها" to "كتاب «حصن المسلم» للشيخ سعيد بن علي بن وهف القحطاني رحمه الله، من النسخة المفرّغة HisnElMuslim (رخصة MIT).",
        "نموذج التعرف الصوتي" to "quran-asr-tiny (رخصة MIT)، يعمل على الجهاز عبر ONNX Runtime (رخصة MIT).",
        "التلاوات الصوتية" to "تُشغَّل من EveryAyah.com وMP3Quran.net وWay2Quran.com مباشرة، والحقوق لأصحابها من القرّاء والناشرين.",
        "توقيت آيات هيثم الدخين" to "QUD Technologies - Qur'anic Universal Audio (https://qud.dev)، برخصة QUA Dataset License 1.0 المنشورة في github.com/QUD-Technologies/quranic-universal-audio. يجلبه التطبيق من مصدره مباشرة.",
        "توقيت آيات وديع اليمني ومصطفى اللاهوني" to "Quran Word Timings (github.com/muslimappuz/quran-word-timings)، رخصة CC BY 4.0. أُخذت منه بدايات الآيات.",
        "توقيت آيات عبد العزيز شوكري وعبد العزيز سحيم" to "استُخرج لهذا التطبيق بمطابقة التلاوة على نص المصحف آلياً، وقد يتقدم التظليل أو يتأخر قليلاً في بعض الآيات.",
        "كتب المكتبة" to "مدونة OpenITI، الإصدار 2025.1.9 (رخصة CC BY-NC-SA 4.0). الكتب لمؤلفين توفوا حتى سنة 1340 هـ، فهي في الملك العام، ولم يُغيَّر من ألفاظها شيء. أُزيلت رموز الترقيم الآلي وحدها.",
        "التفسير الميسّر (V1.0.1)" to "الناشر: مجمع الملك فهد لطباعة المصحف الشريف. المصدر: موسوعة القرآن الكريم QuranEnc.com.",
        "المختصر في التفسير (V1.0.0)" to "الناشر: مركز تفسير للدراسات القرآنية. المصدر: موسوعة القرآن الكريم QuranEnc.com.",
        "بقية التفاسير" to "مشروع tafsir_api (رخصة MIT) ومصادره، ومنها Quranpedia. التفاسير لأصحابها، ومعظمها في الملك العام.",
        "حساب المواقيت" to "مكتبة Adhan من Batoul Apps (رخصة MIT).",
        "الخطوط" to "أميري وأميري قرآن وIBM Plex Sans Arabic وNoto Naskh Arabic (رخصة SIL OFL 1.1).",
    )) item { Panel { Text(t, style = MaterialTheme.typography.titleMedium); Muted(d) } }
    item { Muted("إذا وجدت خطأ في نص أو تخريج فأبلغنا عبر واتساب من أسفل صفحة المزيد لنصححه.") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DisplayScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    Page("المظهر والخط", back) {
        item { Panel { Text("الوضع", style = MaterialTheme.typography.titleMedium); for (m in ThemeMode.entries) ChoiceRow(m.title, set.theme == m) { app.edit { it.copy(theme = m) } } } }
        item { Panel {
            Text("حجم الخط", style = MaterialTheme.typography.titleMedium)
            Text("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", style = dhikrStyle(24))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((v, t) in listOf(.9f to "صغير", 1f to "عادي", 1.15f to "كبير", 1.3f to "أكبر", 1.5f to "الأكبر")) FilterChip(set.fontScale == v, { app.edit { it.copy(fontScale = v) } }, { Text(t) }) }
        } }
        item { Panel {
            SwitchRow("الأرقام العربية ١٢٣", set.arabicDigits, "أوقفها لعرض 123.") { v -> app.edit { it.copy(arabicDigits = v) } }
            SwitchRow("تقليل الحركة", set.reduceMotion, "يتبع أيضاً إعداد النظام.") { v -> app.edit { it.copy(reduceMotion = v) } }
            SwitchRow("إبقاء الشاشة مضاءة أثناء العدّ", set.keepScreenOn) { v -> app.edit { it.copy(keepScreenOn = v) } }
        } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertsScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    Page("التنبيهات والاهتزاز", back) {
        item { Panel { Text("طريقة التنبيه", style = MaterialTheme.typography.titleMedium); for (m in AlertMode.entries) ChoiceRow(m.title, set.alertMode == m) { app.edit { it.copy(alertMode = m) } } } }
        item { Panel { Text("النغمة", style = MaterialTheme.typography.titleMedium); for (t in Tone.entries) ChoiceRow(t.title, set.tone == t, { IconButton({ app.alerts.play(t) }) { Icon(Ico.Play, "تجربة ${t.title}") } }) { app.edit { it.copy(tone = t) } } } }
        item { Panel { Text("نمط الاهتزاز", style = MaterialTheme.typography.titleMedium); for (b in Buzz.entries) ChoiceRow(b.title, set.buzz == b, { IconButton({ app.alerts.buzz(b) }) { Icon(Ico.Play, "تجربة ${b.title}") } }) { app.edit { it.copy(buzz = b) } } } }
        item { Panel {
            Text("متى أُنبَّه؟", style = MaterialTheme.typography.titleMedium)
            SwitchRow("عند تحقيق الهدف", set.alertGoal) { v -> app.edit { it.copy(alertGoal = v) } }
            SwitchRow("عند الانتقال إلى الذكر التالي", set.alertNext) { v -> app.edit { it.copy(alertNext = v) } }
            SwitchRow("عند اكتمال الوِرد", set.alertWird) { v -> app.edit { it.copy(alertWird = v) } }
            SwitchRow("اهتزاز خفيف عند العدّ باللمس", set.tapFeedback) { v -> app.edit { it.copy(tapFeedback = v) } }
        } }
        item { Panel {
            Text("تنبيه كل عدد معين", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((n, t) in listOf(0 to "بدون", 33 to "33", 100 to "100")) FilterChip(set.alertEvery == n, { app.edit { it.copy(alertEvery = n) } }, { Text(t.local()) }) }
            NumberField(set.alertEvery, "عدد مخصص", Modifier.fillMaxWidth()) { v -> app.edit { it.copy(alertEvery = v) } }
        } }
    }
}

@Composable
fun RemindersScreen(back: () -> Unit) {
    val context = LocalContext.current
    val app = context.wird
    val list by remember { app.dao.reminders() }.collectAsState(emptyList())
    var blocked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> blocked = !ok }
    fun store(r: Reminder) = app.scope.launch { val id = app.dao.save(r); Reminders.schedule(context, if (r.id == 0L) r.copy(id = id) else r) }
    fun pick(r: Reminder) = TimePickerDialog(context, { _, h, m -> store(r.copy(hour = h, minute = m)) }, r.hour, r.minute, false).show()
    Page("التذكيرات اليومية", back) {
        if (list.isEmpty()) item { Empty(Ico.Bell, "أضف وقتاً ليذكّرك التطبيق بوِردك كل يوم.") }
        if (blocked) item { Panel(color = MaterialTheme.colorScheme.tertiaryContainer) { Text("الإشعارات مغلقة لهذا التطبيق، فلن تظهر التذكيرات. فعّلها من إعدادات الهاتف.") } }
        items(list, key = { it.id }) { r ->
            Panel {
                var label by remember(r.id) { mutableStateOf(r.label) }
                SwitchRow(timeText(r.hour, r.minute).local(), r.enabled) { on -> store(r.copy(enabled = on)) }
                OutlinedTextField(label, { label = it.take(40); store(r.copy(label = label)) }, Modifier.fillMaxWidth(), label = { Text("نص التذكير") }, singleLine = true, shape = MaterialTheme.shapes.medium)
                Row { FilledTonalButton({ pick(r) }) { Text("تغيير الوقت") }; IconButton({ app.scope.launch { Reminders.cancel(context, r); app.dao.delete(r) } }) { Icon(Ico.Delete, "حذف التذكير") } }
            }
        }
        item {
            Button({
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                pick(Reminder(hour = if (list.isEmpty()) 6 else 17, minute = 0, label = if (list.isEmpty()) "أذكار الصباح" else "أذكار المساء"))
            }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Icon(Ico.Plus, null, Modifier.size(18.dp)); Text("إضافة تذكير", Modifier.padding(start = 8.dp)) }
        }
        item { Muted("قد يؤخر أندرويد التذكير دقائق قليلة لتوفير البطارية.") }
    }
}

fun timeText(h: Int, m: Int) = "${if (h % 12 == 0) 12 else h % 12}:${m.toString().padStart(2, '0')} ${if (h < 12) "صباحاً" else "مساءً"}"

@SuppressLint("MissingPermission")
@Composable
fun PrayerScreen(back: () -> Unit) {
    val context = LocalContext.current
    val app = context.wird
    val set = LocalSettings.current
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    fun locate() {
        val lm = context.getSystemService(LocationManager::class.java)
        val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in lm.allProviders && lm.isProviderEnabled(it) }
        if (provider == null) { note = "خدمة الموقع مغلقة. فعّلها أو اختر مدينتك من القائمة."; return }
        note = "يحدد موقعك…"
        fun use(l: android.location.Location?) {
            if (l == null) { note = "تعذر تحديد الموقع. اختر مدينتك من القائمة."; return }
            app.edit { it.copy(latitude = l.latitude, longitude = l.longitude, placeName = "موقعي الحالي") }; note = "تم ضبط الموقع."
        }
        val last = try { lm.getLastKnownLocation(provider) } catch (e: SecurityException) { null }
        if (last != null) use(last)
        else if (Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(provider, null, context.mainExecutor) { use(it) }
        else @Suppress("DEPRECATION") lm.requestSingleUpdate(provider, { use(it) }, null)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) locate() else note = "لا بأس، اختر مدينتك من القائمة." }
    Page("المدينة والمواقيت", back) {
        item { Panel {
            Text(if (set.placeName.isEmpty()) "لم تُحدد المدينة بعد" else "الموقع: ${set.placeName}", style = MaterialTheme.typography.titleMedium)
            FilledTonalButton({ if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate() else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }) {
                Icon(Ico.Pin, null, Modifier.size(18.dp)); Text("استخدام موقعي", Modifier.padding(start = 8.dp))
            }
            Muted(note.ifEmpty { "يُحفظ الموقع التقريبي على هاتفك فقط." })
        } }
        item { SearchField(query, "ابحث عن مدينة") { query = it } }
        item { Panel { for (c in Prayer.cities.filter { query.isBlank() || org.alwird.engine.ArabicText.searchKey(it.name).contains(org.alwird.engine.ArabicText.searchKey(query)) }.take(if (query.isBlank()) 10 else 12))
            ChoiceRow(c.name, set.placeName == c.name) { app.edit { it.copy(latitude = c.lat, longitude = c.lon, placeName = c.name) } }
            if (query.isBlank()) Muted("اكتب اسم المدينة لتظهر بقية المدن.")
        } }
        item { Panel { Text("طريقة الحساب", style = MaterialTheme.typography.titleMedium); Prayer.methods.forEachIndexed { i, m -> ChoiceRow(m.first, set.method == i) { app.edit { it.copy(method = i) } } }
            SwitchRow("العصر على المذهب الحنفي", set.hanafiAsr) { v -> app.edit { it.copy(hanafiAsr = v) } } } }
        item { Panel {
            Text("تعديل التاريخ الهجري", style = MaterialTheme.typography.titleMedium)
            Text(Prayer.hijri(LocalDate.now(), set.hijriShift).local())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (d in -2..2) FilterChip(set.hijriShift == d, { app.edit { it.copy(hijriShift = d) } }, { Text((if (d > 0) "+$d" else "$d").local()) }) }
        } }
        item { Muted("المواقيت حساب فلكي تقريبي، فاعتمد أذان مسجدك عند الاختلاف.") }
    }
}

@Composable
fun VoiceScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val set = LocalSettings.current
    val all by remember { app.dao.dhikrs() }.collectAsState(emptyList())
    val recorder = remember { Recorder() }
    DisposableEffect(Unit) { onDispose { recorder.stop() } }
    val level by recorder.level.collectAsState()
    var phase by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<CalibrationResult?>(null) }
    var times by remember { mutableIntStateOf(5) }
    var picked by remember { mutableStateOf<Long?>(null) }
    var slider by remember(set.sensitivity) { mutableFloatStateOf(set.sensitivity) }
    val dhikr = all.firstOrNull { it.id == (picked ?: set.lastDhikr) } ?: all.firstOrNull()
    val start = rememberMicGate({ phase = "denied" }) {
        val d = dhikr ?: return@rememberMicGate
        phase = "rec"; result = null
        app.scope.launch {
            val pcm = recorder.record(60)
            phase = "work"
            result = if (pcm == null) null else withContext(Dispatchers.Default) {
                Calibration.run(app.model.get(), pcm, ListenerConfig(d.text, all.map { it.text } + org.alwird.engine.KnownPhrases.all, countLongerForms = set.countLongerForms), times)
            }
            phase = if (pcm == null) "busy" else "done"
            result?.sensitivity?.let { v -> app.edit { it.copy(sensitivity = v) } }
        }
    }
    Page("المسبحة الصوتية", back) {
        item { Panel {
            Text("الحساسية", style = MaterialTheme.typography.titleMedium)
            Slider(slider, { slider = it }, onValueChangeFinished = { app.edit { it.copy(sensitivity = slider) } }, modifier = Modifier.semantics { contentDescription = "حساسية العدّ" })
            Row { Muted("أدق", Modifier.weight(1f)); Muted("أكثر تسامحاً") }
            Muted("إن فاتته تكرارات فزد التسامح، وإن عدّ ما لم تقله فاتجه إلى الأدق.")
        } }
        item { Panel {
            Text("معايرة صوتك", style = MaterialTheme.typography.titleMedium)
            Text("ردّد الذكر عدداً معلوماً بسرعتك ولهجتك المعتادة، فيختار التطبيق الحساسية المناسبة لك.", style = MaterialTheme.typography.bodyMedium)
            if (dhikr != null) {
                Text(dhikr.text, style = dhikrStyle(22), color = MaterialTheme.colorScheme.primary)
                FilledTonalButton({ picked = all[(all.indexOfFirst { it.id == dhikr.id } + 1) % all.size].id }, enabled = phase != "rec" && phase != "work") { Text("ذكر آخر") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (n in listOf(5, 10, 20)) FilterChip(times == n, { times = n }, { Text("$n مرات".local()) }) }
            if (phase == "rec") Button({ recorder.stop() }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("انتهيت من الترديد  (الصوت ${(level * 100).toInt()}٪)".local()) }
            else Button(start, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = phase != "work" && dhikr != null) { Icon(Ico.Mic, null, Modifier.size(20.dp)); Text(if (phase == "work") "يحلل صوتك…" else "ابدأ المعايرة", Modifier.padding(start = 8.dp)) }
            val r = result
            when {
                phase == "denied" -> Muted("يلزم إذن الميكروفون للمعايرة.")
                phase == "busy" -> Muted("الميكروفون مشغول الآن. أوقف جلسة الاستماع ثم أعد المحاولة.")
                phase == "done" && r?.sensitivity != null -> Text("تم. عدّ التطبيق ${r.expected} من ${r.expected}، وضُبطت الحساسية على صوتك.".local(), color = MaterialTheme.colorScheme.primary)
                phase == "done" && r != null -> { Text("أقرب نتيجة كانت ${r.closestCount} من ${r.expected}، فلم تتغير الحساسية. قرّب الهاتف وأعد المحاولة في مكان أهدأ.".local()); if (r.heard.isNotEmpty()) Muted("ما سمعه: ${r.heard.take(160)}") }
            }
        } }
        item { Panel {
            SwitchRow("احتساب الصيغ الأطول", set.countLongerForms, "مثال: يحسب «سبحان الله وبحمده» ضمن «سبحان الله». الأصل ألا يُحسب.") { v -> app.edit { it.copy(countLongerForms = v) } }
            SwitchRow("متابعة العدّ بعد الهدف", set.continueAfterGoal, "أوقفها ليتوقف العدّ عند بلوغ الهدف.") { v -> app.edit { it.copy(continueAfterGoal = v) } }
        } }
        item { Muted("يتعرف المحرك على الأذكار بالعربية على هاتفك مباشرة. لا يوجد محرك يصيب دائماً، لذلك تجد زري الزيادة والإنقاص والتراجع في شاشة العدّ.") }
    }
}

@Composable
fun StatsScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val history by remember { app.dao.history() }.collectAsState(emptyList())
    val top by remember { app.dao.top() }.collectAsState(emptyList())
    val sessions by remember { app.dao.sessions() }.collectAsState(emptyList())
    var open by remember { mutableStateOf<String?>(null) }
    val detail by produceState(emptyList<DayCount>(), open, history) { value = open?.let { app.dao.dayDetail(it) } ?: emptyList() }
    val days = history.filter { it.total > 0 }
    val today = LocalDate.now()
    val week = (6 downTo 0).map { today.minusDays(it.toLong()) }.map { d -> d to (days.firstOrNull { it.day == d.toString() }?.total ?: 0) }
    Page("الإحصائيات والسجل", back) {
        if (days.isEmpty()) { item { Empty(Ico.Chart, "سيظهر سجلك هنا بعد أول جلسة.") }; return@Page }
        item { Panel {
            Row(Modifier.fillMaxWidth()) {
                for ((n, l) in listOf(days.sumOf { it.total } to "المجموع", week.sumOf { it.second } to "آخر 7 أيام", streak(days.map { it.day }, today) to "أيام متتالية"))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(n.local(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary); Muted(l.local()) }
            }
        } }
        item { Panel {
            Text("هذا الأسبوع", style = MaterialTheme.typography.titleMedium)
            val max = week.maxOf { it.second }.coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((d, n) in week) Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (n > 0) Text(n.local(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Box(Modifier.fillMaxWidth(.62f).height((4 + 110f * n / max).dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(if (n == 0) MaterialTheme.colorScheme.outlineVariant else if (d == today) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary))
                    Text(listOf("إثن", "ثلا", "أرب", "خمي", "جمع", "سبت", "أحد")[d.dayOfWeek.value - 1], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } }
        item { SectionTitle("الأكثر ترديداً") }
        item { Panel { for (t in top) Row(verticalAlignment = Alignment.CenterVertically) { Text(t.label, Modifier.weight(1f), style = dhikrStyle(19), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(t.total.local(), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium) } } }
        item { SectionTitle("الأيام السابقة") }
        items(days.take(60), key = { it.day }) { d ->
            Panel(onClick = { open = if (open == d.day) null else d.day }) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(Prayer.gregorian(LocalDate.parse(d.day)).local(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Text(d.total.local(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                if (open == d.day) for (x in detail) Row { Text(x.label, Modifier.weight(1f), style = dhikrStyle(17), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(x.count.local(), Modifier.padding(start = 12.dp)) }
            }
        }
        if (sessions.isNotEmpty()) {
            item { SectionTitle("آخر الجلسات") }
            items(sessions.take(20), key = { "s${it.id}" }) { s -> Panel {
                Text(s.dhikrText, style = dhikrStyle(18), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Muted("${s.count} مرة في ${duration(s.seconds * 1000L)}، ${if (s.byVoice) "بالصوت" else "باللمس"}".local())
            } }
        }
    }
}
