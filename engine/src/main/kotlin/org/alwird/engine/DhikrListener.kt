package org.alwird.engine

import kotlin.math.max
import kotlin.math.min

/** What to count and how strictly. */
data class ListenerConfig(
    val target: String,
    /** Every other phrase the app knows; the ones related to the target are used to tell them apart. */
    val otherPhrases: List<String> = emptyList(),
    /** 0 = strictest, 1 = most forgiving. */
    val sensitivity: Float = 0.5f,
    /** When true, a longer phrase that contains the target also counts as the target. */
    val countLongerForms: Boolean = false,
)

/**
 * Microphone samples in, confirmed repetitions out. All work happens on the device.
 *
 * Audio is analysed in overlapping windows. Every moment is seen by several windows, their opinions
 * are averaged, and the averaged stream is passed to the counter exactly once, so overlap makes the
 * result steadier without ever counting a sound twice.
 */
class DhikrListener(
    private val model: AcousticModel,
    config: ListenerConfig,
    private val window: Window = Window(),
    private val onRow: ((FloatArray) -> Unit)? = null,
    tuning: PhraseCounter.Tuning = PhraseCounter.Tuning(),
) {
    /** Analysis window in 10 ms frames; every part must be a multiple of the model's subsampling. */
    data class Window(val left: Int = 320, val step: Int = 48, val right: Int = 96, val loudness: Float = 0.5f, val blend: Int = 2) { val size get() = left + step + right }

    private companion object {
        const val SPEECH_MARGIN = 1.0f
        const val HANGOVER = 60
        /** Output frames at the end of a window that lack context and are ignored. */
        const val EDGE = 6
    }

    private val LEFT = window.left
    private val STEP = window.step
    private val RIGHT = window.right
    private val WINDOW = window.size

    private val fbank = Fbank()
    private val frames = ArrayList<FloatArray>()
    private val energies = ArrayList<Float>()
    private var noise = Float.NaN
    private var quietFor = HANGOVER
    private val rivals: List<String> = relatedPhrases(config)
    private val counter = PhraseCounter(model.alphabet, listOf(config.target) + rivals, toleranceOf(config.sensitivity), tuning)
    private val countsAsTarget: BooleanArray
    private val greedy = StringBuilder()
    private var lastToken = 0

    /** Length of one output frame in seconds of real time. */
    val secondsPerFrame = model.subsampling * Fbank.HOP / Fbank.SAMPLE_RATE.toDouble()

    /** True while the current window holds something louder than the room. */
    var hearingSpeech = false
        private set

    /** Repetitions heard but still awaiting confirmation; show them at once, save only confirmed ones. */
    val tentative: Int get() = counter.tentative().count { countsAsTarget[it.phrase] }

    internal fun newest(): List<Hit> = counter.tentative().filter { countsAsTarget[it.phrase] }.reversed()

    /** Raw letters heard so far, for diagnostics and dictation. */
    val heard: String get() = greedy.toString().replace(ArabicText.WORD_SEPARATOR, ' ').trim()

    init {
        val key = ArabicText.normalize(config.target).replace(" ", "")
        countsAsTarget = BooleanArray(rivals.size + 1) { i ->
            i == 0 || (config.countLongerForms && ArabicText.normalize(rivals[i - 1]).replace(" ", "").contains(key))
        }
        val quiet = FloatArray(Fbank.BINS) { -13f }
        repeat(LEFT) { frames += quiet; energies += -13f }
    }

    /** Feeds samples in -1..1 at 16 kHz and returns repetitions confirmed by them. */
    fun accept(samples: FloatArray, count: Int = samples.size): List<Hit> {
        for (f in fbank.accept(samples, count)) { frames += f; energies += Fbank.Energy.of(f) }
        val hits = ArrayList<Hit>()
        while (frames.size >= WINDOW) step(hits)
        return hits
    }

    /** Processes the tail of the recording. The listener must not be used afterwards. */
    fun finish(): List<Hit> {
        val hits = ArrayList<Hit>(accept(FloatArray(Fbank.HOP * (RIGHT + STEP))))
        hits += counter.finish().filter { countsAsTarget[it.phrase] }
        return hits
    }

    /** Sums of log-probabilities for output frames from the start of the current window, and how many windows spoke. */
    private val sums = ArrayList<FloatArray>()
    private val votes = ArrayList<Int>()

    private fun step(hits: MutableList<Hit>) {
        val gain = analyseLevel()
        val outputs = STEP / model.subsampling
        val from = LEFT / model.subsampling
        val total = WINDOW / model.subsampling
        while (sums.size < total) { sums += FloatArray(model.alphabet.size); votes += 0 }
        if (hearingSpeech) {
            val probs = model.run(frames.subList(0, WINDOW), gain)
            // Each window speaks for its fresh part and, with [Window.blend] > 1, for what follows it.
            val until = min(min(from + outputs * window.blend, total - EDGE), probs.size)
            for (i in from until until) { val s = sums[i]; for (k in s.indices) s[k] += probs[i][k]; votes[i]++ }
        }
        for (i in from until from + outputs) {
            val s = sums[i]
            if (votes[i] == 0) feed(silence, hits) else { for (k in s.indices) s[k] /= votes[i]; feed(s, hits) }
        }
        sums.subList(0, outputs).clear(); votes.subList(0, outputs).clear()
        frames.subList(0, STEP).clear()
        energies.subList(0, STEP).clear()
    }

    private val silence = FloatArray(model.alphabet.size) { if (it == 0) 0f else -12f }

    private fun feed(row: FloatArray, hits: MutableList<Hit>) {
        onRow?.invoke(row)
        var best = 0
        for (k in 1 until row.size) if (row[k] > row[best]) best = k
        if (best != 0 && best != lastToken) greedy.append(model.alphabet[best])
        lastToken = best
        if (greedy.length > 4000) greedy.delete(0, 2000)
        for (h in counter.accept(row)) if (countsAsTarget[h.phrase]) hits += h
    }

    /** Tracks the room's noise level and returns the gain that brings speech to a normal level. */
    private fun analyseLevel(): Float {
        val fresh = energies.subList(LEFT, WINDOW).sorted()
        val floor = fresh[fresh.size / 10]
        noise = when {
            noise.isNaN() -> min(floor, -2f)
            floor < noise -> noise + (floor - noise) * 0.5f
            else -> noise + min(floor - noise, 0.03f)
        }
        val loud = fresh[fresh.size * 9 / 10]
        val speech = loud > max(noise + SPEECH_MARGIN, -13.5f)
        quietFor = if (speech) 0 else quietFor + STEP
        hearingSpeech = quietFor < HANGOVER + LEFT / 2
        val peak = energies.subList(0, WINDOW).sorted()[WINDOW * 9 / 10]
        // Only quiet speech is lifted; normal levels are left as recorded.
        return (window.loudness - peak).coerceIn(0f, 7f)
    }
}

/** Maps the user-facing 0..1 slider to the share of a phrase that may be misheard. */
fun toleranceOf(sensitivity: Float): Float = 0.13f + 0.24f * sensitivity.coerceIn(0f, 1f)

/** Known phrases that contain the target, longest first. */
fun relatedPhrases(config: ListenerConfig): List<String> {
    val target = ArabicText.normalize(config.target).replace(" ", "")
    return config.otherPhrases
        .distinctBy { ArabicText.normalize(it).replace(" ", "") }
        .filter {
            val other = ArabicText.normalize(it).replace(" ", "")
            other.length >= 4 && other.length <= 90 && other != target && other.contains(target)
        }
        .sortedByDescending { it.length }
        .take(24)
}
