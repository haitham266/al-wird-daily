package org.alwird.daily.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A scrolling page with a title bar; content stays readable on tablets. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack) { Icon(Ico.Back, "رجوع") }
            Text(
                title, Modifier.weight(1f).padding(horizontal = if (onBack == null) 12.dp else 4.dp).semantics { heading() },
                style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground,
            )
            actions()
        }
        LazyColumn(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().weight(1f), state = state,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = MaterialTheme.colorScheme.surfaceContainerLow, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = color)
    val inner: @Composable ColumnScope.() -> Unit = { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
    if (onClick == null) Card(modifier.fillMaxWidth(), MaterialTheme.shapes.large, colors, CardDefaults.cardElevation(1.dp), content = inner)
    else Card(onClick, modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, colors = colors, elevation = CardDefaults.cardElevation(1.dp), content = inner)
}

@Composable fun SectionTitle(text: String) = Text(
    text, Modifier.padding(top = 10.dp, start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary,
)

@Composable fun Muted(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun IconBadge(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary, size: Int = 42) =
    Box(Modifier.size(size.dp).clip(CircleShape).background(tint.copy(alpha = .14f)), Alignment.Center) { Icon(icon, null, Modifier.size((size * .55f).dp), tint = tint) }

/** One tappable row: icon, title, optional detail. */
@Composable
fun NavRow(icon: ImageVector, title: String, detail: String? = null, onClick: () -> Unit) = Panel(onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        IconBadge(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Muted(detail)
        }
        Icon(Ico.Go, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun SwitchRow(title: String, on: Boolean, detail: String? = null, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Switch) { change(!on) }.heightIn(min = 52.dp).padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.bodyLarge); if (detail != null) Muted(detail) }
    Switch(on, null)
}

@Composable
fun ChoiceRow(title: String, on: Boolean, trailing: @Composable () -> Unit = {}, pick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.RadioButton, onClick = pick).heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) { RadioButton(on, null); Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); trailing() }

@Composable
fun Confirm(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(action) } }, dismissButton = { TextButton(onDismiss) { Text("إلغاء") } },
)

@Composable
fun Empty(icon: ImageVector, text: String) = Column(
    Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
) { IconBadge(icon, size = 64); Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }

/** A quiet lattice of eight-pointed stars, used only behind headers. */
@Composable
fun StarLattice(modifier: Modifier, color: Color) = Canvas(modifier) {
    val cell = 56.dp.toPx(); val big = cell * .5f; val small = big * .765f
    val stroke = Stroke(1.dp.toPx())
    var y = 0f
    while (y < size.height + cell) {
        var x = 0f
        while (x < size.width + cell) {
            val path = Path()
            for (i in 0 until 16) {
                val a = PI * i / 8; val r = if (i % 2 == 0) big else small
                val p = Offset(x + (r * sin(a)).toFloat(), y - (r * cos(a)).toFloat())
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close(); drawPath(path, color, style = stroke)
            x += cell
        }
        y += cell
    }
}
