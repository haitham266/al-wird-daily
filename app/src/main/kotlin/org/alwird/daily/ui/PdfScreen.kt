package org.alwird.daily.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.alwird.daily.WirdApp
import org.alwird.daily.library.BookInfo
import org.alwird.daily.wird
import java.io.File
import java.io.IOException

/** One page is open at a time: the system's renderer allows no more. */
private class Pdf(file: File) {
    private val lock = Mutex()
    private val renderer = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
    private var closed = false
    val sizes: List<Float> = List(renderer.pageCount) { i -> renderer.openPage(i).use { it.width.toFloat() / it.height.coerceAtLeast(1) } }

    suspend fun draw(at: Int, width: Int): Bitmap? = withContext(Dispatchers.IO) { lock.withLock {
        if (closed) null else renderer.openPage(at).use { p ->
            Bitmap.createBitmap(width, (width / sizes[at]).toInt().coerceIn(1, 5000), Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE); p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
        }
    } }

    fun close() = runBlocking { lock.withLock { closed = true; renderer.close() } }
}

/** The words of a PDF page by page; null where this Android cannot give them. Scanned pages come back blank. */
suspend fun pdfText(app: WirdApp, b: BookInfo): List<String>? = if (Build.VERSION.SDK_INT < 35) null else withContext(Dispatchers.IO) {
    val own = app.shelf.dao.own(b.id) ?: throw IOException("gone")
    ParcelFileDescriptor.open(app.shelf.ownFile(own), ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { r -> List(r.pageCount) { i -> r.openPage(i).use { p -> p.textContents.joinToString("\n") { it.text }.trim() } } }
    }
}

@Composable
fun PdfScreen(id: String, go: (String) -> Unit, back: () -> Unit) {
    val app = LocalContext.current.wird
    val context = LocalContext.current
    val opened by produceState<Result<Triple<BookInfo, Pdf, Int>>?>(null, id) {
        value = try {
            val own = app.shelf.dao.own(id) ?: throw IOException("gone")
            val info = app.shelf.info(own); app.shelf.remember(info)
            val pdf = withContext(Dispatchers.IO) { Pdf(app.shelf.ownFile(own)) }
            Result.success(Triple(info, pdf, (app.shelf.dao.book(id)?.para ?: 0).coerceIn(0, pdf.sizes.lastIndex)))
        } catch (e: IOException) { Result.failure(e) } catch (e: SecurityException) { Result.failure(e) }
    }
    val r = opened ?: return Page("", back) {}
    val (info, pdf, start) = r.getOrNull() ?: return Page("", back) { item { Empty(Ico.Library, "تعذر فتح هذا الملف.") } }
    DisposableEffect(pdf) { onDispose { app.scope.launch(Dispatchers.IO) { pdf.close() } } }
    val list = rememberLazyListState(start)
    val at by remember { derivedStateOf { list.firstVisibleItemIndex } }
    val count = pdf.sizes.size
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    val now by app.speaker.now.collectAsState()
    val speaking = now?.takeIf { it.key == id }
    val life = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) { snapshotFlow { at }.collectLatest { delay(400); app.scope.launch { app.shelf.dao.read(id, it, (it + 1f) / count, System.currentTimeMillis()) } } }
    LaunchedEffect(Unit) { life.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(15_000); app.shelf.spend(id, seconds = 15) } } }
    LaunchedEffect(speaking?.para) { speaking?.let { if (it.playing && !list.isScrollInProgress && it.para != at) list.animateScrollToItem(it.para) } }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Ico.Back, "رجوع") }
            Column(Modifier.weight(1f)) { Text(info.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Muted("الصفحة ${at + 1} من $count".local()) }
            IconButton({ zoom = (zoom - .5f).coerceAtLeast(1f) }, enabled = zoom > 1f) { Icon(Ico.Minus, "تصغير الصفحة") }
            IconButton({ zoom = (zoom + .5f).coerceAtMost(3f) }, enabled = zoom < 3f) { Icon(Ico.Plus, "تكبير الصفحة") }
            IconButton({ if (speaking != null) app.speaker.toggle() else listen(app, info, context, at) }) { Icon(if (speaking?.playing == true) Ico.Pause else Ico.Headphones, if (speaking?.playing == true) "إيقاف" else "استمع إلى الكتاب", tint = MaterialTheme.colorScheme.primary) }
        }
        LinearProgressIndicator({ (at + 1f) / count }, Modifier.fillMaxWidth(), drawStopIndicator = {})
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val page = maxWidth * zoom
            val pixels = with(LocalDensity.current) { page.toPx().toInt() }.coerceIn(200, 2600)
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                LazyColumn(Modifier.width(page), list, PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(count) { i ->
                        val image by produceState<Bitmap?>(null, i, pixels) { value = pdf.draw(i, pixels) }
                        Box(Modifier.fillMaxWidth().aspectRatio(pdf.sizes[i]).background(Color.White)) { image?.let { Image(it.asImageBitmap(), "الصفحة ${i + 1}", Modifier.fillMaxSize()) } }
                    }
                }
            }
        }
        if (speaking != null) Box(Modifier.padding(8.dp)) { SpeechControls(go, "الصفحة") }
    }
}
