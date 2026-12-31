package org.alwird.daily.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import org.alwird.daily.counter.Mic
import org.alwird.daily.counter.Session
import org.alwird.daily.wird
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Runs [granted] once the microphone is allowed, asking first if needed. */
@Composable
fun rememberMicGate(denied: () -> Unit, granted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true) granted() else denied()
    }
    return {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) granted()
        else ask.launch(if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.RECORD_AUDIO))
    }
}

fun duration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(java.util.Locale.ROOT, s / 60, s % 60)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CounterScreen(back: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val set = LocalSettings.current
    val control = app.session
    val live by control.session.collectAsState()
    var focus by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf("") }
    val start = rememberMicGate({ asking = "mic" }) { control.startListening() }

    if (set.keepScreenOn) DisposableEffect(Unit) {
        val w = (context as? Activity)?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val s = live
    if (s == null) { Page("المسبحة", back) { item { Empty(Ico.Beads, "اختر ذكراً لتبدأ العدّ.") } }; return }
    if (s.finished) { Summary(s) { control.close(); back() }; return }
    val listening = s.mic == Mic.LISTENING || s.mic == Mic.STARTING || s.mic == Mic.INTERRUPTED

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Ico.Back, "رجوع مع إبقاء الجلسة") }
            Text(if (focus) "" else s.wirdName ?: "المسبحة الذكية", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            IconButton({ focus = !focus }) { Icon(Ico.Focus, if (focus) "الخروج من وضع التركيز" else "وضع التركيز", tint = if (focus) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (s.wirdId != 0L && !focus) Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LinearProgressIndicator({ s.wirdFraction }, Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)), color = MaterialTheme.colorScheme.tertiary, trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {})
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted("الذكر ${s.index + 1} من ${s.items.size}".local(), Modifier.weight(1f))
                TextButton({ control.select(s.index - 1) }, enabled = s.index > 0) { Text("السابق") }
                TextButton({ control.select(s.index + 1) }, enabled = s.index < s.items.lastIndex) { Text("التالي") }
            }
        }
        val text = s.current.dhikr.text
        Text(
            text, Modifier.widthIn(max = 640.dp).padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center,
            style = dhikrStyle(if (text.length < 40) 34 else if (text.length < 110) 26 else 21),
        )
        Ring(s, tappable = !listening) { control.add(1); if (set.tapFeedback) app.alerts.tick() }
        Status(s)

        AnimatedVisibility(!focus) {
            FlowRow(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, maxItemsInEachRow = 4) {
                Fact("الهدف", s.current.target.local()); Fact("المتبقي", s.remaining.local()); Fact("هذه الجلسة", s.sessionCount.local()); Elapsed(s)
            }
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                listening -> Button({ control.pause() }, Modifier.heightIn(min = 56.dp), colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary)) {
                    Icon(Ico.Pause, null, Modifier.size(22.dp)); Text("إيقاف مؤقت", Modifier.padding(start = 8.dp))
                }
                s.mic == Mic.PAUSED -> Button({ control.resume() }, Modifier.heightIn(min = 56.dp)) { Icon(Ico.Mic, null, Modifier.size(22.dp)); Text("استئناف", Modifier.padding(start = 8.dp)) }
                else -> Button(start, Modifier.heightIn(min = 56.dp)) { Icon(Ico.Mic, null, Modifier.size(22.dp)); Text("بدء الاستماع", Modifier.padding(start = 8.dp)) }
            }
            FilledTonalButton({ control.finish() }, Modifier.heightIn(min = 56.dp)) { Icon(Ico.Stop, null, Modifier.size(20.dp)); Text("إنهاء", Modifier.padding(start = 8.dp)) }
        }
        AnimatedVisibility(!focus) {
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Tool(Ico.Minus, "إنقاص") { control.add(-1) }
                Tool(Ico.Undo, "تراجع", s.canUndo) { control.undo() }
                Tool(Ico.Reset, "تصفير", s.current.done > 0) { asking = "reset" }
                Tool(Ico.Plus, "زيادة") { control.add(1) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    when (asking) {
        "reset" -> Confirm("تصفير العدّ؟", "سيعود عدّ هذا الذكر اليوم إلى الصفر. يمكنك التراجع بعدها مباشرة.", "تصفير", { asking = "" }) { control.reset() }
        "mic" -> Confirm("المسبحة تحتاج الميكروفون", "لا يُستخدم الميكروفون إلا أثناء الجلسة التي تبدؤها أنت، ولا يُسجَّل صوتك ولا يغادر هاتفك. يمكنك منح الإذن من إعدادات التطبيق، أو العدّ يدوياً باللمس.", "فتح الإعدادات", { asking = "" }) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
    }
}

@Composable private fun Fact(label: String, value: String) = Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground); Muted(label)
}

@Composable
private fun Elapsed(s: Session) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(s.runningSince) { while (s.runningSince != null) { now = SystemClock.elapsedRealtime(); delay(500) } }
    Fact("المدة", duration(s.elapsed(maxOf(now, s.runningSince ?: 0))).local())
}

@Composable
private fun Tool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) =
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FilledTonalIconButton(onClick, Modifier.size(54.dp), enabled = enabled) { Icon(icon, label) }
        Muted(label)
    }

/**
 * The counter: an arc for the day's goal around a string of 33 beads that fills with every count,
 * like the misbaha it replaces.
 */
@Composable
private fun Ring(s: Session, tappable: Boolean, onTap: () -> Unit) {
    val set = LocalSettings.current
    val calm = LocalCalm.current
    val part by animateFloatAsState(s.fraction, if (calm) snap() else tween(350), label = "goal")
    val done = s.current.done
    val filled = if (done == 0) 0 else (done - 1) % 33 + 1
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
        // Leaves room for every control on one screen of an ordinary phone.
        val side = min(min(maxWidth - 32.dp, 330.dp), (LocalConfiguration.current.screenHeightDp * .36f).dp.coerceAtLeast(200.dp))
        Box(
            Modifier.size(side).testTag("ring").clip(CircleShape)
                .then(if (tappable) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = "عدّ مرة") { onTap() } else Modifier)
                .semantics(mergeDescendants = true) {
                    contentDescription = "المنجز ${digits(done, set)} من ${digits(s.current.target, set)}"
                    stateDescription = "${digits((s.fraction * 100).toInt(), set)} بالمئة"
                },
            Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                val w = 9.dp.toPx()
                val box = Size(size.width - w, size.height - w); val at = Offset(w / 2, w / 2)
                drawArc(colors.surfaceVariant, 0f, 360f, false, at, box, style = Stroke(w))
                if (part > 0) drawArc(accent, -90f, -360f * part, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
                val r = size.width / 2 - w - 15.dp.toPx(); val bead = (r * PI / 33 * .78f).toFloat()
                for (i in 0 until 33) {
                    val a = 2 * PI * (i + .5) / 33
                    val c = Offset(center.x - (r * sin(a)).toFloat(), center.y - (r * cos(a)).toFloat())
                    if (i < filled) drawCircle(if (i == filled - 1) Gold else colors.tertiary, if (i == filled - 1) bead * 1.18f else bead, c)
                    else drawCircle(colors.outlineVariant, bead * .8f, c)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Sized in dp: the number already fills the ring, so text scaling must not push it out.
                val size = when (done.toString().length) { 1, 2, 3 -> .27f; 4 -> .22f; 5 -> .18f; else -> .14f }
                Text(done.local(), Modifier.testTag("count"), color = colors.onBackground, fontFamily = PlexArabic, fontWeight = FontWeight.SemiBold,
                    fontSize = with(LocalDensity.current) { (side * size).toSp() }, lineHeight = with(LocalDensity.current) { (side * size * 1.25f).toSp() }, maxLines = 1)
                Text("${(s.fraction * 100).toInt()}٪".local(), color = colors.tertiary, fontFamily = PlexArabic, fontWeight = FontWeight.Medium,
                    fontSize = with(LocalDensity.current) { (side * .065f).toSp() })
            }
        }
    }
}

@Composable
private fun Status(s: Session) {
    val level by LocalContext.current.wird.session.level.collectAsState()
    val colors = MaterialTheme.colorScheme
    val done = s.current.done >= s.current.target
    Column(Modifier.widthIn(max = 480.dp).padding(horizontal = 24.dp).heightIn(min = 52.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val text = when {
            s.message != null -> s.message
            s.mic == Mic.LISTENING -> "يستمع عبر ${s.source ?: "الميكروفون"}"
            s.mic == Mic.STARTING -> "يجهّز الاستماع…"
            s.mic == Mic.PAUSED -> "متوقف مؤقتاً، الميكروفون مغلق"
            done -> "اكتمل الهدف، تقبّل الله منك"
            else -> "المس الدائرة للعدّ، أو ابدأ الاستماع"
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = if (s.mic == Mic.FAILED) colors.error else colors.onSurfaceVariant)
        if (s.mic == Mic.LISTENING) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(22.dp).semantics { contentDescription = "مستوى الصوت" }) {
            for (i in 0 until 15) {
                val shape = 1f - kotlin.math.abs(i - 7) / 9f
                Box(Modifier.size(width = 4.dp, height = (4 + 18 * level * shape).dp).clip(RoundedCornerShape(2.dp)).background(if (level * 15 > kotlin.math.abs(i - 7) * 2) colors.primary else colors.outlineVariant))
            }
        }
    }
}

@Composable
private fun Summary(s: Session, close: () -> Unit) = Column(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
) {
    IconBadge(Ico.Star, MaterialTheme.colorScheme.tertiary, 84)
    Text("تقبّل الله منك", style = dhikrStyle(32).copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground)
    Text("في هذه الجلسة", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(s.sessionCount.local(), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
    Text("المدة ${duration(s.activeMs)}".local(), style = MaterialTheme.typography.bodyLarge)
    for (i in s.items) Panel(Modifier.widthIn(max = 560.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(i.dhikr.text, Modifier.weight(1f), style = dhikrStyle(19))
            Text("${i.done} / ${i.target}".local(), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium, color = if (i.done >= i.target) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Button(close, Modifier.widthIn(min = 200.dp).heightIn(min = 52.dp)) { Text("تم") }
}
