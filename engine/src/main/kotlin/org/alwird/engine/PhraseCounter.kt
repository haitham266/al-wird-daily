package org.alwird.engine

import kotlin.math.max
import kotlin.math.min

/** One recognised phrase. Frame numbers are output frames (40 ms each) since the session began. */
data class Hit(val phrase: Int, val startFrame: Int, val endFrame: Int)

/**
 * Counts phrases in a continuous stream of letter probabilities.
 *
 * The whole stream is explained as a sequence of known phrases and "anything else" (filler), and
 * the cheapest explanation wins (Viterbi token passing). This is what gives the counter its rules:
 *
 *  - No silence is needed between repetitions, because a phrase may start on the very frame after
 *    the previous one ends.
 *  - A sound is never counted twice: each frame belongs to exactly one phrase.
 *  - An incomplete phrase costs more than calling it filler, so it is not counted.
 *  - A longer known phrase explains more sound than the shorter one inside it, so
 *    "سبحان الله وبحمده" is not counted as "سبحان الله".
 *
 * Costs are measured in units of one clearly wrong letter.
 */
class PhraseCounter(
    alphabet: CharArray,
    phrases: List<String>,
    /** Share of a phrase (by letter weight) that may be misheard and still count. */
    private val tolerance: Float,
    private val tuning: Tuning = Tuning(),
) {
    /** Costs found by measuring on the evaluation set (tools/voice-eval). */
    data class Tuning(
        /** Log-probability gap that counts as a completely wrong letter while some other sound is heard. */
        val wrong: Float = 8f,
        /** The same while nothing is heard: a missing sound is stronger evidence than an unclear one. */
        val wrongAtBlank: Float = 6f,
        /** Share of a single word that may be wrong, so half-said words never pass. */
        val wordTolerance: Float = 0.6f,
        /** Cost per frame of a long silence between two words of a phrase. */
        val pause: Float = 0.06f,
        /** The same inside a word, where speakers do not pause. */
        val innerPause: Float = 0.08f,
        /** A longer known phrase must be at least this clear, however forgiving the user's setting is. */
        val rivalTolerance: Float = 0.2f,
        /** Cost of hearing a neighbouring sound (غ for ق or خ, س for ص) instead of the letter itself. */
        val neighbour: Float = 0.4f,
        /** Weight of the closing ه of "الله", which fast speech swallows. */
        val closingHa: Float = 0.35f,
        /** Tighter limit for the last word, which is the one missing from a cut-off phrase. */
        val lastWordTolerance: Float = 0.65f,
    )

    /** [cost] is the total cost of the story when this hit was made, so later costs can be told apart. */
    private class Node(val prev: Node?, val hit: Hit?, val depth: Int, val cost: Double)

    private class Phrase(val letters: IntArray, val weight: FloatArray, val wordLimit: FloatArray, val wordStart: BooleanArray, val bonus: Float) {
        val n = letters.size
        // Index i = "i letters done". `on` sits on letter i, `gap` waits after it.
        val on = DoubleArray(n + 1) { INF }
        val gap = DoubleArray(n + 1) { INF }
        val onWord = FloatArray(n + 1)
        val gapWord = FloatArray(n + 1)
        val onFrom = arrayOfNulls<Node>(n + 1)
        val gapFrom = arrayOfNulls<Node>(n + 1)
        val onStart = IntArray(n + 1)
        val gapStart = IntArray(n + 1)
        val gapSince = IntArray(n + 1)
        // Best way to have i letters done at the end of the previous frame, deletions included.
        val done = DoubleArray(n + 1)
        val doneWord = FloatArray(n + 1)
        val doneFrom = arrayOfNulls<Node>(n + 1)
        val doneStart = IntArray(n + 1)
    }

    companion object {
        private const val INF = 1e12
        /** Silent frames that cost nothing: the model marks a letter once, not for its whole length. */
        private const val FREE_WAIT = 6
        /** A longer phrase that has made no progress for this many frames no longer delays a hit. */
        private const val STALLED = 9
        /** Share of a longer phrase that may be wrong while it still delays a hit. */
        private const val CLEAN = 0.15
        /** Absolute limit on that delay. */
        private const val MAX_WAIT = 150

        private val neighbours = listOf("غخقك", "سصثز", "تطد", "حهع", "ذزظضد", "لن", "اوي", "اه")

        private fun letterWeight(word: String, i: Int, closingHa: Float): Float = when (word[i]) {
            'ا' -> if (i == 0 && word.length > 2 && word[1] != 'ل') 0.6f else 0.25f
            'ء' -> 0.25f
            'ل' -> if (i > 0 && word[i - 1] == 'ل') 0.4f else 0.8f
            'و', 'ي' -> 0.7f
            'ه' -> if (i == word.lastIndex && word.endsWith("لله")) closingHa else 0.8f
            else -> 1f
        }
    }

    private val size = alphabet.size
    private val weak = BooleanArray(size) { it > 0 && alphabet[it] in "اءويه${ArabicText.WORD_SEPARATOR}" }
    private val separator = alphabet.indexOf(ArabicText.WORD_SEPARATOR)
    private val graph: List<Phrase>
    private val near = Array(size) { a -> (0 until size).filter { b -> a != b && neighbours.any { alphabet[a] in it && alphabet[b] in it } }.toIntArray() }
    private val letterCost = FloatArray(size)
    private var root = 0.0
    private var rootFrom = Node(null, null, 0, 0.0)
    private var committed = 0
    private var frame = 0

    init {
        graph = phrases.mapIndexed { index, text ->
            // The first phrase is the target; the rest exist only to tell it apart.
            val share = if (index == 0) tolerance else min(tolerance, tuning.rivalTolerance)
            val words = ArabicText.words(text)
            require(words.isNotEmpty()) { "phrase has no Arabic letters: $text" }
            val ids = ArrayList<Int>(); val w = ArrayList<Float>()
            val limit = ArrayList<Float>(); val starts = ArrayList<Boolean>()
            for ((at, word) in words.withIndex()) {
                val wordShare = if (at == words.lastIndex) tuning.lastWordTolerance else tuning.wordTolerance
                val ws = word.indices.map { letterWeight(word, it, tuning.closingHa) }
                for (i in word.indices) {
                    ids += alphabet.indexOf(word[i]); w += ws[i]
                    limit += max(0.45f, ws.sum() * wordShare); starts += (i == 0)
                }
            }
            Phrase(ids.toIntArray(), w.toFloatArray(), limit.toFloatArray(), starts.toBooleanArray(), w.sum() * share)
        }
    }

    /** Feeds one frame of log-probabilities; returns the hits that became certain. */
    fun accept(logProbs: FloatArray): List<Hit> {
        var best = 0
        for (k in 1 until size) if (logProbs[k] > logProbs[best]) best = k
        val top = logProbs[best]
        val scale = if (best == 0) tuning.wrongAtBlank else tuning.wrong
        val blankCost = min((top - logProbs[0]) / tuning.wrong, when {
            best == separator -> 0.03f
            best != 0 && weak[best] -> 0.2f
            else -> 0.9f
        })

        for (k in 1 until size) letterCost[k] = min((top - logProbs[k]) / scale, 1f)
        // Fast speech blurs a letter into its neighbours; accept them at a small price.
        val soft = FloatArray(size) { k -> var c = letterCost[k]; for (n in near[k]) c = min(c, letterCost[n] + tuning.neighbour); c }

        var newRoot = root
        var newFrom = rootFrom
        for ((id, p) in graph.withIndex()) {
            // Close over deletions using the previous frame's states.
            p.done[0] = root; p.doneWord[0] = 0f; p.doneFrom[0] = rootFrom; p.doneStart[0] = frame
            for (i in 1..p.n) {
                val on = p.on[i]; val gap = p.gap[i]
                if (on <= gap) { p.done[i] = on; p.doneWord[i] = p.onWord[i]; p.doneFrom[i] = p.onFrom[i]; p.doneStart[i] = p.onStart[i] }
                else { p.done[i] = gap; p.doneWord[i] = p.gapWord[i]; p.doneFrom[i] = p.gapFrom[i]; p.doneStart[i] = p.gapStart[i] }
                val w = p.weight[i - 1]
                val wordSoFar = (if (p.wordStart[i - 1]) 0f else p.doneWord[i - 1]) + w
                val skipped = p.done[i - 1] + w
                if (skipped < p.done[i] && wordSoFar <= p.wordLimit[i - 1]) {
                    p.done[i] = skipped; p.doneWord[i] = wordSoFar
                    p.doneFrom[i] = p.doneFrom[i - 1]; p.doneStart[i] = p.doneStart[i - 1]
                }
            }
            for (i in p.n downTo 1) {
                val letter = p.letters[i - 1]
                val w = p.weight[i - 1]
                val cost = soft[letter] * w
                // Wait after letter i. A longer wait inside a phrase slowly gets less likely.
                val stay = p.on[i] < p.gap[i]
                val waiting = !stay && frame - p.gapSince[i] > FREE_WAIT
                val g = (if (stay) p.on[i] else p.gap[i]) + blankCost + when {
                    !waiting -> 0f
                    i == p.n || p.wordStart[i] -> tuning.pause
                    else -> tuning.innerPause
                }
                val gWord = (if (stay) p.onWord[i] else p.gapWord[i]) + blankCost
                val gFrom = if (stay) p.onFrom[i] else p.gapFrom[i]
                val gStart = if (stay) p.onStart[i] else p.gapStart[i]
                // Say letter i, either continuing it or arriving from i-1.
                val enter = p.done[i - 1]
                val before = if (p.wordStart[i - 1]) 0f else p.doneWord[i - 1]
                if (p.on[i] <= enter) { p.on[i] += cost; p.onWord[i] += cost }
                else {
                    p.on[i] = enter + cost; p.onWord[i] = before + cost
                    p.onFrom[i] = p.doneFrom[i - 1]; p.onStart[i] = p.doneStart[i - 1]
                }
                if (p.onWord[i] > p.wordLimit[i - 1]) p.on[i] = INF
                if (gWord > p.wordLimit[i - 1]) p.gap[i] = INF
                else { p.gap[i] = g; p.gapWord[i] = gWord; p.gapFrom[i] = gFrom; p.gapStart[i] = gStart; if (stay) p.gapSince[i] = frame }
            }
            // Finish: the last letter may itself have been swallowed.
            var end = p.on[p.n]; var from = p.onFrom[p.n]; var start = p.onStart[p.n]
            val w = p.weight[p.n - 1]
            if (p.n > 1 && p.on[p.n - 1] + w < end && p.onWord[p.n - 1] + w <= p.wordLimit[p.n - 1]) {
                end = p.on[p.n - 1] + w; from = p.onFrom[p.n - 1]; start = p.onStart[p.n - 1]
            }
            if (end - p.bonus < newRoot - 1e-6) {
                newRoot = end - p.bonus
                newFrom = Node(from, Hit(id, start, frame), from!!.depth + 1, newRoot)
            }
        }
        root = newRoot
        rootFrom = newFrom
        frame++
        return confirm(false)
    }

    /** Hits already believed but not yet certain, oldest last. They can still be withdrawn. */
    fun tentative(): List<Hit> {
        val out = ArrayList<Hit>()
        var n: Node? = rootFrom
        while (n != null && n.depth > committed) { n.hit?.let(out::add); n = n.prev }
        return out
    }

    /** Ends the stream and returns whatever was still waiting for confirmation. */
    fun finish(): List<Hit> = confirm(true)

    private fun ancestor(node: Node, depth: Int): Node? {
        var n: Node? = node
        while (n != null && n.depth > depth) n = n.prev
        return n
    }

    private fun confirm(force: Boolean): List<Hit> {
        val out = ArrayList<Hit>()
        while (rootFrom.depth > committed) {
            val candidate = ancestor(rootFrom, committed + 1)!!
            val hit = candidate.hit!!
            val waited = frame - 1 - hit.endFrame
            if (!force && waited < MAX_WAIT && challenged(candidate)) break
            committed++
            // Any story that disagrees with a confirmed hit is dropped, so it can never be recounted.
            for (p in graph) for (i in 1..p.n) {
                if (p.on[i] < INF && ancestor(p.onFrom[i]!!, committed) !== candidate) p.on[i] = INF
                if (p.gap[i] < INF && ancestor(p.gapFrom[i]!!, committed) !== candidate) p.gap[i] = INF
            }
            out += hit
        }
        if (rootFrom.depth == committed && rootFrom.prev != null) trim()
        return out
    }

    /**
     * True while a longer phrase that is being said cleanly could still end up a better explanation
     * than [candidate]. A muddled or stalled one does not hold up the count.
     */
    private fun challenged(candidate: Node): Boolean {
        for (p in graph) {
            var soFar = 0f
            for (i in 1 until p.n) {
                soFar += p.weight[i - 1]
                val limit = CLEAN * soFar + 0.1
                if (rivals(p.on[i], p.onFrom[i], p.bonus, limit, candidate)) return true
                if (frame - p.gapSince[i] < STALLED && rivals(p.gap[i], p.gapFrom[i], p.bonus, limit, candidate)) return true
            }
        }
        return false
    }

    private fun rivals(cost: Double, from: Node?, bonus: Float, limit: Double, candidate: Node) =
        cost < INF && cost - bonus < root && cost - from!!.cost <= limit && ancestor(from, committed + 1) !== candidate

    /** Forgets confirmed history so a session of thousands of repetitions stays small. */
    private fun trim() {
        val fresh = Node(null, rootFrom.hit, 0, rootFrom.cost)
        val old = rootFrom
        val moved = HashMap<Node, Node>()
        fun move(n: Node): Node = if (n === old) fresh else moved.getOrPut(n) { Node(move(n.prev!!), n.hit, n.depth - committed, n.cost) }
        for (p in graph) for (i in 1..p.n) {
            if (p.on[i] < INF) p.onFrom[i] = move(p.onFrom[i]!!)
            if (p.gap[i] < INF) p.gapFrom[i] = move(p.gapFrom[i]!!)
        }
        rootFrom = fresh
        committed = 0
    }

    val framesSeen get() = frame
}
