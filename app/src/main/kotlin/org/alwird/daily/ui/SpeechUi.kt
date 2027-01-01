package org.alwird.daily.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.widget.Toast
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.alwird.daily.WirdApp
import org.alwird.daily.data.Settings
import org.alwird.daily.speech.SampleScript
import org.alwird.daily.wird

fun openSpeechSettings(context: Context) {
    for (action in listOf("com.android.settings.TTS_SETTINGS", TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA, android.provider.Settings.ACTION_SETTINGS))
        try { context.startActivity(Intent(action)); return } catch (e: ActivityNotFoundException) { continue }
    Toast.makeText(context, "افتح إعدادات الهاتف ثم «تحويل النص إلى كلام».", Toast.LENGTH_LONG).show()
}

private val rates = listOf(.7f, .85f, 1f, 1.25f, 1.5f, 1.75f, 2f)
private fun rateText(v: Float, s: Settings) = digits("×" + if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString(), s)

/** The bar above the tabs while a book or a tafsir is read aloud. */
@Composable
fun SpeechBar(go: (String) -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val now by app.speaker.now.collectAsState()
    val n = now ?: return
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Row(Modifier.fillMaxWidth().clickable { if (n.fix) openSpeechSettings(context) else go(n.route) }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.title.local(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(n.error ?: n.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = if (n.error != null) 8 else 1, overflow = TextOverflow.Ellipsis, color = if (n.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onTertiaryContainer)
            }
            IconButton({ app.speaker.step(-1) }) { Icon(Ico.Previous, "الفقرة السابقة") }
            if (n.loading) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
            else IconButton({ app.speaker.toggle() }) { Icon(if (n.playing) Ico.Pause else Ico.Play, if (n.playing) "إيقاف القراءة مؤقتاً" else "متابعة القراءة") }
            IconButton({ app.speaker.step(1) }) { Icon(Ico.Next, "الفقرة التالية") }
            IconButton({ app.speaker.stop() }) { Icon(Ico.Close, "إغلاق القارئ") }
        }
    }
}

/** The full set of controls, inside the reader and the tafsir sheet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeechControls(go: (String) -> Unit, chapters: String = "الفصل") {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val set = LocalSettings.current
    val now by app.speaker.now.collectAsState()
    val sleep by app.speaker.sleepAt.collectAsState()
    val n = now ?: return
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            n.error?.let { Text(it, Modifier.padding(8.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            if (n.fix) FilledTonalButton({ openSpeechSettings(context) }) { Text("فتح إعدادات النطق في الهاتف") }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                IconButton({ app.speaker.chapter(-1) }) { Icon(Ico.Previous, "$chapters السابق") }
                IconButton({ app.speaker.step(-1) }) { Icon(Ico.Back, "الفقرة السابقة") }
                FilledIconButton({ app.speaker.toggle() }, Modifier.size(52.dp)) {
                    if (n.loading) CircularProgressIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    else Icon(if (n.playing) Ico.Pause else Ico.Play, if (n.playing) "إيقاف القراءة مؤقتاً" else "متابعة القراءة")
                }
                IconButton({ app.speaker.step(1) }) { Icon(Ico.Go, "الفقرة التالية") }
                IconButton({ app.speaker.chapter(1) }) { Icon(Ico.Next, "$chapters التالي") }
                IconButton({ app.speaker.stop() }) { Icon(Ico.Close, "إغلاق القارئ") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                var speeds by remember { mutableStateOf(false) }
                Box {
                    AssistChip({ speeds = true }, { Text("السرعة ${rateText(set.speechRate, set)}") })
                    DropdownMenu(speeds, { speeds = false }) { for (v in rates) DropdownMenuItem({ Text(rateText(v, set)) }, { speeds = false; hear(app) { it.copy(speechRate = v) } }) }
                }
                var timers by remember { mutableStateOf(false) }
                Box {
                    AssistChip({ timers = true }, { Text(when { sleep < 0 -> "عند نهاية الفصل"; sleep > 0 -> "يتوقف ${clock(java.time.Instant.ofEpochMilli(sleep))}"; else -> "مؤقت النوم" }) }, leadingIcon = { Icon(Ico.Timer, null, Modifier.size(18.dp)) })
                    DropdownMenu(timers, { timers = false }) {
                        for ((m, t) in listOf(0 to "بدون مؤقت", 10 to "بعد 10 دقائق", 20 to "بعد 20 دقيقة", 30 to "بعد 30 دقيقة", 60 to "بعد ساعة", -1 to "عند نهاية الفصل")) DropdownMenuItem({ Text(t.local()) }, { timers = false; app.speaker.sleep(m) })
                    }
                }
                AssistChip({ go("speech") }, { Text("الصوت") }, leadingIcon = { Icon(Ico.Sound, null, Modifier.size(18.dp)) })
            }
        }
    }
}

/** Saves the setting first, so that the reading goes on with it. */
private fun hear(app: WirdApp, change: (Settings) -> Settings) = app.scope.launch { app.store.update(change); app.settings.first { change(it) == it }; app.speaker.refresh() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeechScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val set = LocalSettings.current
    val voices by app.speaker.voices.collectAsState()
    val engines by app.speaker.engines.collectAsState()
    val now by app.speaker.now.collectAsState()
    LaunchedEffect(set.speechEngine) { app.speaker.prepare() }
    fun use(change: (Settings) -> Settings) = hear(app, change)
    Page("القراءة الصوتية", back) {
        item { Muted("تقرأ المكتبة بصوت محرك النطق المثبّت في هاتفك، مجاناً وبلا حساب. أما القرآن فلا يُتلى إلا بأصوات القرّاء.") }
        item { Panel {
            Text("الصوت العربي", style = MaterialTheme.typography.titleMedium)
            val list = voices
            when {
                list == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Muted("جارٍ قراءة الأصوات من محرك النطق") }
                list.isEmpty() -> Text("لم يعرض محرك النطق أصواتاً عربية. نزّل اللغة العربية من إعدادات النطق في الهاتف، ثم عد إلى هنا.", color = MaterialTheme.colorScheme.error)
                else -> {
                    val chosen = list.firstOrNull { it.name == set.speechVoice } ?: list.first()
                    for (v in list) ChoiceRow(v.title.local(), v == chosen, { Muted(if (v.online) "يحتاج إنترنت" else "بلا إنترنت") }) { use { it.copy(speechVoice = v.name) } }
                    Muted("لا تذكر أغلب المحركات هل الصوت لرجل أم امرأة، فجرّب كل صوت واختر ما يناسبك.")
                }
            }
            FilledTonalButton({ if (now?.key == SampleScript.key && now?.playing == true) app.speaker.pause() else app.speaker.play(SampleScript) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Icon(Ico.Play, null, Modifier.size(20.dp)); Text("تجربة الصوت", Modifier.padding(start = 8.dp)) }
            now?.takeIf { it.key == SampleScript.key }?.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        } }
        item { Panel {
            Text("السرعة", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (v in rates) FilterChip(set.speechRate == v, { use { it.copy(speechRate = v) } }, { Text(rateText(v, set)) }) }
            Text("درجة الصوت", style = MaterialTheme.typography.titleMedium)
            var pitch by remember(set.speechPitch) { mutableFloatStateOf(set.speechPitch) }
            Slider(pitch, { pitch = it }, valueRange = .6f..1.5f, steps = 8, onValueChangeFinished = { use { it.copy(speechPitch = pitch) } })
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Muted("أغلظ"); Muted("أرفع") }
        } }
        if (engines.size > 1 || (engines.isNotEmpty() && voices?.isEmpty() == true)) item { Panel {
            Text("محرك النطق", style = MaterialTheme.typography.titleMedium)
            ChoiceRow("محرك الهاتف المعتاد", set.speechEngine.isEmpty()) { app.edit { it.copy(speechEngine = "", speechVoice = "") } }
            for (e in engines) ChoiceRow(e.title, set.speechEngine == e.name) { app.edit { it.copy(speechEngine = e.name, speechVoice = "") } }
        } }
        item { NavRow(Ico.Download, "تنزيل أصوات عربية", "من إعدادات النطق في الهاتف") { openSpeechSettings(context) } }
    }
}
