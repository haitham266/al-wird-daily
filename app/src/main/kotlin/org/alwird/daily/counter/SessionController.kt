package org.alwird.daily.counter

import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.alwird.daily.WirdApp
import org.alwird.daily.data.Dhikr
import org.alwird.daily.data.SessionLog
import org.alwird.daily.data.WirdDb
import org.alwird.engine.ListenerConfig
import java.time.LocalDate

enum class Mic { OFF, STARTING, LISTENING, PAUSED, INTERRUPTED, FAILED }

data class SessionItem(val dhikr: Dhikr, val target: Int, val done: Int)

data class Session(
    val items: List<SessionItem>,
    val index: Int,
    val wirdId: Long,
    val wirdName: String?,
    val autoAdvance: Boolean,
    val mic: Mic = Mic.OFF,
    /** Why listening is interrupted or failed, in words for the user. */
    val message: String? = null,
    val source: String? = null,
    val sessionCount: Int = 0,
    val canUndo: Boolean = false,
    /** Active time so far; [runningSince] is set while the clock runs. */
    val activeMs: Long = 0,
    val runningSince: Long? = null,
    val finished: Boolean = false,
) {
    val current get() = items[index]
    val remaining get() = maxOf(0, current.target - current.done)
    val fraction get() = if (current.target == 0) 0f else (current.done.toFloat() / current.target).coerceIn(0f, 1f)
    val wirdFraction get() = items.sumOf { minOf(it.done, it.target) }.toFloat() / items.sumOf { it.target }.coerceAtLeast(1)
    fun elapsed(now: Long = SystemClock.elapsedRealtime()) = activeMs + (runningSince?.let { now - it } ?: 0)
}

/**
 * The single source of truth for a counting session, shared by the screen, the notification and the
 * microphone service. Every count is written to the database at once, so nothing is lost if the
 * system stops the app.
 */
class SessionController(private val app: WirdApp) {
    private class Change(val item: Int, val day: String, val delta: Int)

    private val state = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = state.asStateFlow()
    val level = MutableStateFlow(0f)

    private val lock = Mutex()
    private val undo = ArrayDeque<Change>()
    private var startedAt = 0L
    private var usedVoice = false
    private var countedFor = HashMap<String, Int>()
    private var day = today()

    private fun today() = LocalDate.now().toString()

    /** Opens a free session for one dhikr, or a whole wird when [wirdId] is not 0. */
    fun open(dhikrId: Long, wirdId: Long) {
        app.scope.launch {
            val now = state.value
            if (now != null && !now.finished && now.wirdId == wirdId && (now.current.dhikr.id == dhikrId || (wirdId != 0L && dhikrId == 0L))) return@launch
            if (now != null && !now.finished) finish()
            lock.withLock { load(dhikrId, wirdId) }
        }
    }

    private suspend fun load(dhikrId: Long, wirdId: Long) {
        day = today()
        val wird = if (wirdId != 0L) app.dao.wird(wirdId) else null
        val items = if (wird != null) app.dao.items(wirdId).mapNotNull { i ->
            app.dao.dhikr(i.dhikrId)?.let { SessionItem(it, i.target, app.dao.count(day, wirdId, it.id) ?: 0) }
        } else listOfNotNull(app.dao.dhikr(dhikrId)?.let { SessionItem(it, it.goal, app.dao.count(day, 0, it.id) ?: 0) })
        if (items.isEmpty()) return
        val chosen = items.indexOfFirst { it.dhikr.id == dhikrId }
        val index = if (chosen >= 0) chosen else items.indexOfFirst { it.done < it.target }.coerceAtLeast(0)
        undo.clear(); countedFor = HashMap(); usedVoice = false
        startedAt = System.currentTimeMillis()
        state.value = Session(items, index, if (wird != null) wirdId else 0, wird?.name, wird?.autoAdvance ?: false)
        remember()
    }

    private suspend fun remember() {
        val s = state.value ?: return
        app.store.update { it.copy(lastDhikr = s.current.dhikr.id, lastWird = s.wirdId) }
    }

    /** Adds repetitions heard by the microphone ([voice]) or entered by hand. */
    fun add(n: Int, voice: Boolean = false, expected: Long? = null) {
        app.scope.launch {
            lock.withLock {
                rollDay()
                val s = state.value ?: return@withLock
                if (s.finished) return@withLock
                // Repetitions confirmed just after moving on still belong to the dhikr that was said.
                val index = if (expected == null || s.current.dhikr.id == expected) s.index
                else s.items.indexOfLast { it.dhikr.id == expected }.takeIf { it >= 0 } ?: return@withLock
                val before = s.items[index].done
                if (n < 0 && before == 0) return@withLock
                if (n > 0 && before >= s.items[index].target && !app.settings.value.continueAfterGoal) return@withLock
                if (voice) usedVoice = true
                apply(index, maxOf(n, -before))
                undo.addLast(Change(index, day, maxOf(n, -before)))
                if (undo.size > 100) undo.removeFirst()
                if (s.runningSince == null && !voice) startClock()
                state.update { it?.copy(canUndo = true) }
                if (n > 0) react(index, before, before + n)
            }
        }
    }

    private suspend fun apply(index: Int, delta: Int) {
        val s = state.value ?: return
        val item = s.items[index]
        val done = app.dao.add(day, s.wirdId, item.dhikr.id, item.dhikr.text, delta)
        countedFor.merge(item.dhikr.text, delta, Int::plus)
        state.value = s.copy(
            items = s.items.toMutableList().also { it[index] = item.copy(done = done) },
            sessionCount = maxOf(0, s.sessionCount + delta),
        )
    }

    /** After midnight the day's counters start again; yesterday's rows stay in the history. */
    private suspend fun rollDay() {
        val now = today()
        if (now == day) return
        day = now
        undo.clear()
        state.value = state.value?.let { s ->
            s.copy(items = s.items.map { it.copy(done = app.dao.count(day, s.wirdId, it.dhikr.id) ?: 0) }, canUndo = false)
        }
    }

    private suspend fun react(index: Int, before: Int, after: Int) {
        val s = state.value ?: return
        val set = app.settings.value
        val item = s.items[index]
        if (before < item.target && after >= item.target) {
            val allDone = s.items.all { it.done >= it.target }
            val next = s.items.indices.firstOrNull { it > s.index && s.items[it].done < s.items[it].target }
                ?: s.items.indices.firstOrNull { s.items[it].done < s.items[it].target }
            when {
                s.wirdId != 0L && allDone -> if (set.alertWird) app.alerts.notify(set)
                s.wirdId != 0L && s.autoAdvance && next != null -> {
                    if (set.alertNext || set.alertGoal) app.alerts.notify(set)
                    state.value = state.value?.copy(index = next)
                    remember()
                }
                else -> if (set.alertGoal) app.alerts.notify(set)
            }
        } else if (set.alertEvery > 0 && after / set.alertEvery > before / set.alertEvery) app.alerts.notify(set)
    }

    fun undo() {
        app.scope.launch {
            lock.withLock {
                val last = undo.removeLastOrNull() ?: return@withLock
                apply(last.item, -last.delta)
                state.update { it?.copy(canUndo = undo.isNotEmpty()) }
            }
        }
    }

    fun reset() {
        app.scope.launch {
            lock.withLock {
                val s = state.value ?: return@withLock
                val done = s.current.done
                if (done == 0) return@withLock
                apply(s.index, -done)
                undo.addLast(Change(s.index, day, -done))
                state.update { it?.copy(canUndo = true) }
            }
        }
    }

    fun select(index: Int) {
        app.scope.launch {
            lock.withLock { state.value = state.value?.let { if (index in it.items.indices) it.copy(index = index) else it }; remember() }
        }
    }

    // --- microphone ---

    fun startListening() {
        val s = state.value ?: return
        if (s.finished) return
        setMic(Mic.STARTING)
        try {
            ContextCompat.startForegroundService(app, Intent(app, ListeningService::class.java))
        } catch (e: IllegalStateException) {
            setMic(Mic.FAILED, "تعذر بدء الاستماع من الخلفية. افتح التطبيق ثم اضغط بدء الاستماع.")
        }
    }

    fun pause() { stopClock(); if (state.value?.mic.let { it != Mic.OFF && it != Mic.FAILED }) setMic(Mic.PAUSED) }

    fun resume() { if (state.value?.mic == Mic.PAUSED || state.value?.mic == Mic.INTERRUPTED) setMic(Mic.STARTING) }

    fun setMic(mic: Mic, message: String? = null, source: String? = null) {
        state.update { s -> s?.copy(mic = mic, message = message, source = source ?: s.source.takeIf { mic != Mic.OFF }) }
        if (mic == Mic.LISTENING) startClock() else stopClock()
        if (mic != Mic.LISTENING) level.value = 0f
    }

    fun setSource(name: String) = state.update { it?.copy(source = name) }

    private fun startClock() = state.update { if (it == null || it.runningSince != null) it else it.copy(runningSince = SystemClock.elapsedRealtime()) }
    private fun stopClock() = state.update { if (it?.runningSince == null) it else it.copy(activeMs = it.elapsed(), runningSince = null) }

    /** Ends the session: the microphone stops at once and the summary is saved. */
    fun finish() {
        val s = state.value ?: return
        if (s.finished) return
        stopClock()
        val seconds = ((state.value?.activeMs ?: 0) / 1000).toInt()
        state.update { it?.copy(finished = true, mic = Mic.OFF, message = null) }
        level.value = 0f
        val counts = countedFor.filterValues { it > 0 }
        val voice = usedVoice; val began = startedAt; val total = counts.values.sum()
        app.scope.launch {
            for ((text, n) in counts) app.dao.log(SessionLog(day = today(), dhikrText = text, count = n, seconds = seconds * n / total, startedAt = began, byVoice = voice))
        }
    }

    fun close() { finish(); state.value = null }

    /** What the listener should count right now. */
    suspend fun listenerConfig(): Pair<Long, ListenerConfig>? {
        val s = state.value ?: return null
        val set = app.settings.value
        val known = app.dao.dhikrs().first().map { it.text } + WirdDb.starters + KnownPhrases.all
        return s.current.dhikr.id to ListenerConfig(s.current.dhikr.text, known, set.sensitivity, set.countLongerForms)
    }
}

/** Common phrases that contain a shorter dhikr, so the counter can tell them apart. */
object KnownPhrases {
    val all = listOf(
        "سبحان الله وبحمده سبحان الله العظيم",
        "سبحان الله وبحمده عدد خلقه ورضا نفسه وزنة عرشه ومداد كلماته",
        "سبحان الله والحمد لله ولا إله إلا الله والله أكبر",
        "سبحان الله العظيم وبحمده",
        "أستغفر الله العظيم",
        "أستغفر الله العظيم وأتوب إليه",
        "أستغفر الله العظيم الذي لا إله إلا هو الحي القيوم وأتوب إليه",
        "الحمد لله رب العالمين",
        "الحمد لله على كل حال",
        "الحمد لله حمدا كثيرا طيبا مباركا فيه",
        "الله أكبر كبيرا",
        "لا إله إلا الله وحده لا شريك له",
        "لا إله إلا الله وحده لا شريك له له الملك وله الحمد وهو على كل شيء قدير",
        "لا إله إلا الله محمد رسول الله",
        "لا إله إلا الله والله أكبر",
        "لا حول ولا قوة إلا بالله العلي العظيم",
        "اللهم صل على محمد وعلى آل محمد",
        "اللهم صل على محمد وآل محمد",
        "اللهم صل وسلم على نبينا محمد وعلى آله وصحبه أجمعين",
        "حسبي الله لا إله إلا هو عليه توكلت وهو رب العرش العظيم",
        "لا إله إلا أنت سبحانك إني كنت من الظالمين",
    )
}
