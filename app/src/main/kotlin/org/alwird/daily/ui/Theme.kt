package org.alwird.daily.ui

import android.provider.Settings.Global
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.alwird.daily.R
import org.alwird.daily.data.Settings
import org.alwird.daily.data.ThemeMode

val Emerald = Color(0xFF0F4A3A)
val EmeraldDeep = Color(0xFF0A3529)
val Gold = Color(0xFFCDAA5C)
val Ivory = Color(0xFFF6EFDD)

private val Light = lightColorScheme(
    primary = Emerald, onPrimary = Color(0xFFFBF7EC), primaryContainer = Color(0xFFD5E5DA), onPrimaryContainer = Color(0xFF08291F),
    secondary = Color(0xFF5C6539), onSecondary = Color.White, secondaryContainer = Color(0xFFE3E6CD), onSecondaryContainer = Color(0xFF242A0F),
    tertiary = Color(0xFF7D611D), onTertiary = Color.White, tertiaryContainer = Color(0xFFF1E3BF), onTertiaryContainer = Color(0xFF3A2C06),
    background = Color(0xFFFBF7EC), onBackground = Color(0xFF1E2621), surface = Color(0xFFFBF7EC), onSurface = Color(0xFF1E2621),
    surfaceVariant = Color(0xFFEFE7D3), onSurfaceVariant = Color(0xFF55574A), surfaceContainerLowest = Color(0xFFFFFDF7),
    surfaceContainerLow = Color(0xFFFFFCF4), surfaceContainer = Color(0xFFF5EFDF), surfaceContainerHigh = Color(0xFFF2EBD9), surfaceContainerHighest = Color(0xFFECE4CF),
    outline = Color(0xFF8A856F), outlineVariant = Color(0xFFDED4BB), error = Color(0xFF9C3424), onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8FCBB2), onPrimary = Color(0xFF06281E), primaryContainer = Color(0xFF1C4A3B), onPrimaryContainer = Color(0xFFCDE9DB),
    secondary = Color(0xFFC2C99B), onSecondary = Color(0xFF2A3012), secondaryContainer = Color(0xFF3A4122), onSecondaryContainer = Color(0xFFE3E8C5),
    tertiary = Color(0xFFD9BB74), onTertiary = Color(0xFF3A2C06), tertiaryContainer = Color(0xFF4D3D14), onTertiaryContainer = Color(0xFFF4E4BB),
    background = Color(0xFF0D1512), onBackground = Color(0xFFE9E4D5), surface = Color(0xFF0D1512), onSurface = Color(0xFFE9E4D5),
    surfaceVariant = Color(0xFF24322C), onSurfaceVariant = Color(0xFFB9BDAF), surfaceContainerLowest = Color(0xFF0A110E),
    surfaceContainerLow = Color(0xFF14201B), surfaceContainer = Color(0xFF18251F), surfaceContainerHigh = Color(0xFF1F2E27), surfaceContainerHighest = Color(0xFF29382F),
    outline = Color(0xFF8B9388), outlineVariant = Color(0xFF33433B), error = Color(0xFFF0A593), onError = Color(0xFF4A120A),
)

/** Colours a dhikr can carry, readable on both themes as an accent. */
val DhikrColors = listOf(Color(0xFF2F7D64), Color(0xFF8A9150), Color(0xFFB08D3E), Color(0xFF3F7F93), Color(0xFFA5644B), Color(0xFF7C6A9A))

val PlexArabic = FontFamily(Font(R.font.plex_arabic_regular), Font(R.font.plex_arabic_medium, FontWeight.Medium), Font(R.font.plex_arabic_semibold, FontWeight.SemiBold))
val Amiri = FontFamily(Font(R.font.amiri_regular), Font(R.font.amiri_bold, FontWeight.Bold))
val Naskh = FontFamily(Font(R.font.noto_naskh))
val AmiriQuran = FontFamily(Font(R.font.amiri_quran))

private fun ui(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = PlexArabic, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val Type = Typography(
    displaySmall = ui(34, 48, FontWeight.SemiBold), headlineMedium = ui(26, 40, FontWeight.SemiBold), headlineSmall = ui(22, 34, FontWeight.SemiBold),
    titleLarge = ui(20, 32, FontWeight.SemiBold), titleMedium = ui(17, 28, FontWeight.Medium), titleSmall = ui(15, 24, FontWeight.Medium),
    bodyLarge = ui(16, 28), bodyMedium = ui(15, 25), bodySmall = ui(13, 21),
    labelLarge = ui(15, 22, FontWeight.Medium), labelMedium = ui(13, 20, FontWeight.Medium), labelSmall = ui(12, 18, FontWeight.Medium),
)

/** Vocalised dhikr text: room above and below the line for the harakat. */
fun dhikrStyle(size: Int) = TextStyle(fontFamily = Amiri, fontSize = size.sp, lineHeight = (size * 1.85f).sp)

val LocalSettings = staticCompositionLocalOf { Settings() }
val LocalCalm = staticCompositionLocalOf { false }

@Composable
fun WirdTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) { ThemeMode.AUTO -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val density = LocalDensity.current
    val animations = Global.getFloat(LocalContext.current.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f)
    CompositionLocalProvider(
        LocalSettings provides settings,
        LocalCalm provides (settings.reduceMotion || animations == 0f),
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(density.density, density.fontScale * settings.fontScale),
    ) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light, typography = Type,
            shapes = Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(22.dp)), content = content,
        )
    }
}

fun digits(n: Int, s: Settings): String = digits(n.toString(), s)
fun digits(text: String, s: Settings): String =
    if (!s.arabicDigits) text else buildString { for (c in text) append(if (c in '0'..'9') '٠' + (c - '0') else c) }

@Composable fun Int.local() = digits(this, LocalSettings.current)
@Composable fun String.local() = digits(this, LocalSettings.current)
