package org.alwird.daily

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.alwird.daily.data.ThemeMode
import org.alwird.daily.ui.AdhkarScreen
import org.alwird.daily.ui.AlertsScreen
import org.alwird.daily.ui.BookScreen
import org.alwird.daily.ui.BooksScreen
import org.alwird.daily.ui.CardsScreen
import org.alwird.daily.ui.FindScreen
import org.alwird.daily.ui.LibraryScreen
import org.alwird.daily.ui.PdfScreen
import org.alwird.daily.ui.ReaderScreen
import org.alwird.daily.ui.ReadingStatsScreen
import org.alwird.daily.ui.SpeechBar
import org.alwird.daily.ui.SpeechScreen
import org.alwird.daily.ui.StorageScreen
import org.alwird.daily.ui.TafsirFavoritesScreen
import org.alwird.daily.ui.TafsirsScreen
import org.alwird.daily.ui.CounterScreen
import org.alwird.daily.ui.DhikrEditScreen
import org.alwird.daily.ui.DisplayScreen
import org.alwird.daily.ui.GroupScreen
import org.alwird.daily.ui.HomeScreen
import org.alwird.daily.ui.Ico
import org.alwird.daily.ui.LocalCalm
import org.alwird.daily.ui.MiniPlayer
import org.alwird.daily.ui.MoreScreen
import org.alwird.daily.ui.PrayerScreen
import org.alwird.daily.ui.QuranScreen
import org.alwird.daily.ui.RecitationScreen
import org.alwird.daily.ui.RemindersScreen
import org.alwird.daily.ui.SourcesScreen
import org.alwird.daily.ui.StatsScreen
import org.alwird.daily.ui.SurahScreen
import org.alwird.daily.ui.TasbihScreen
import org.alwird.daily.ui.VoiceScreen
import org.alwird.daily.ui.WirdEditScreen
import org.alwird.daily.ui.WirdTheme

class MainActivity : ComponentActivity() {
    private var target by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) target = intent.getStringExtra(OPEN)
        setContent {
            val settings by wird.settings.collectAsState()
            val dark = when (settings.theme) { ThemeMode.AUTO -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
            LaunchedEffect(dark) {
                val clear = Color.Transparent.toArgb()
                val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(style, style)
            }
            WirdTheme(settings) { App(target) { target = null } }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); target = intent.getStringExtra(OPEN) }

    companion object { const val OPEN = "open" }
}

private const val SURAH = "surah/{n}/{a}?t={t}"

/** What is being heard: the Quran, or a book. */
@Composable
private fun Bars(go: (String) -> Unit) { SpeechBar(go); MiniPlayer(go) }

private class Tab(val route: String, val title: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "الرئيسية", Ico.Home), Tab("quran", "القرآن", Ico.Book), Tab("tasbih", "المسبحة", Ico.Beads),
    Tab("adhkar", "الأذكار", Ico.Star), Tab("more", "المزيد", Ico.More),
)

@Composable
fun App(target: String?, opened: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(target) { if (target != null) { nav.navigate(target) { launchSingleTop = true }; opened() } }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val full = route == "counter" || route?.startsWith("read/") == true || route?.startsWith("pdf/") == true
    // The home header is dark green in both themes, so its status bar icons are always light.
    val activity = LocalActivity.current
    val lightPage = MaterialTheme.colorScheme.background.luminance() > .5f
    LaunchedEffect(route, lightPage) {
        activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = lightPage && route != "home" }
    }
    fun open(tab: String) = nav.navigate(tab) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true
    }
    val current = when (route) {
        SURAH, "recitation/{n}", "tafsirs", "tafsir-favorites" -> "quran"; "group/{key}" -> "adhkar"; "dhikr/{id}", "wird/{id}" -> "tasbih"
        "home", "quran", "tasbih", "adhkar", "more" -> route; "cards", "library", "books/{key}", "book/{id}", "find", "storage", "reading-stats" -> "home"; else -> "more"
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (maxWidth >= 840.dp) Row {
            if (!full) NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                for (t in tabs) NavigationRailItem(current == t.route, { open(t.route) }, { TabIcon(t, current == t.route) }, label = { TabLabel(t.title) })
            }
            Column(Modifier.weight(1f)) { Box(Modifier.weight(1f)) { Screens(nav) }; if (!full) Bars { nav.navigate(it) { launchSingleTop = true } } }
        } else Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0), bottomBar = {
            if (!full) Column { Bars { nav.navigate(it) { launchSingleTop = true } }
              NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                for (t in tabs) NavigationBarItem(
                    current == t.route, { open(t.route) }, { TabIcon(t, current == t.route) }, label = { TabLabel(t.title) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = if (t.route == "tasbih") Color.Transparent else MaterialTheme.colorScheme.secondaryContainer),
                )
              } }
        }) { pad -> Box(Modifier.padding(pad).consumeWindowInsets(pad)) { Screens(nav) } }
    }
}

/** Five labels share the width of a phone, so they grow with the text size only as far as they fit. */
@Composable
private fun TabLabel(title: String) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.1f))) { Text(title, maxLines = 1, softWrap = false) }
}

/** The misbaha is the heart of the app, so its tab is always filled. */
@Composable
private fun TabIcon(t: Tab, on: Boolean) =
    if (t.route == "tasbih") Box(Modifier.size(width = 54.dp, height = 32.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary), Alignment.Center) {
        Icon(t.icon, null, Modifier.size(24.dp), tint = if (on) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary)
    } else Icon(t.icon, null, Modifier.size(24.dp))

@Composable
private fun Screens(nav: NavHostController) {
    val calm = LocalCalm.current
    val go: (String) -> Unit = { route ->
        if (route in tabs.map { it.route }) nav.navigate(route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
        else nav.navigate(route) { launchSingleTop = !route.startsWith("surah") }
    }
    val back: () -> Unit = { nav.popBackStack() }
    val id = listOf(navArgument("id") { type = NavType.LongType })
    NavHost(
        nav, "home", Modifier.fillMaxSize(),
        enterTransition = { if (calm) EnterTransition.None else fadeIn(tween(220)) }, exitTransition = { if (calm) ExitTransition.None else fadeOut(tween(160)) },
    ) {
        composable("home") { HomeScreen(go) }
        composable("quran") { QuranScreen(go) }
        composable(SURAH, listOf(navArgument("n") { type = NavType.IntType }, navArgument("a") { type = NavType.IntType }, navArgument("t") { defaultValue = "" })) { SurahScreen(it.arguments!!.getInt("n"), it.arguments!!.getInt("a"), it.arguments!!.getString("t").orEmpty(), go, back) }
        composable("recitation/{n}", listOf(navArgument("n") { type = NavType.IntType })) { RecitationScreen(it.arguments!!.getInt("n"), back) }
        composable("tasbih") { TasbihScreen(go) }
        composable("counter") { CounterScreen(back) }
        composable("dhikr/{id}", id) { DhikrEditScreen(it.arguments!!.getLong("id"), back) }
        composable("wird/{id}", id) { WirdEditScreen(it.arguments!!.getLong("id"), back) }
        composable("adhkar") { AdhkarScreen(go) }
        composable("group/{key}") { GroupScreen(it.arguments!!.getString("key")!!, back) }
        composable("more") { MoreScreen(go) }
        composable("stats") { StatsScreen(back) }
        composable("voice") { VoiceScreen(back) }
        composable("alerts") { AlertsScreen(back) }
        composable("reminders") { RemindersScreen(back) }
        composable("prayer") { PrayerScreen(back) }
        composable("display") { DisplayScreen(back) }
        composable("cards") { CardsScreen(back) }
        composable("library") { LibraryScreen(go, back) }
        composable("books/{key}") { BooksScreen(it.arguments!!.getString("key")!!, go, back) }
        composable("book/{id}") { BookScreen(it.arguments!!.getString("id")!!, go, back) }
        composable("find") { FindScreen(go, back) }
        composable("storage") { StorageScreen(go, back) }
        composable("reading-stats") { ReadingStatsScreen(back) }
        composable("read/{id}/{at}?q={q}", listOf(navArgument("at") { type = NavType.IntType }, navArgument("q") { defaultValue = "" })) { ReaderScreen(it.arguments!!.getString("id")!!, it.arguments!!.getInt("at"), it.arguments!!.getString("q").orEmpty(), go, back) }
        composable("pdf/{id}") { PdfScreen(it.arguments!!.getString("id")!!, go, back) }
        composable("tafsirs") { TafsirsScreen(back) }
        composable("tafsir-favorites") { TafsirFavoritesScreen(go, back) }
        composable("speech") { SpeechScreen(back) }
        composable("sources") { SourcesScreen(back) }
    }
}
