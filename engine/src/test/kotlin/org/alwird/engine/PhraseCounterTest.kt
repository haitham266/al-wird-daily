package org.alwird.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/** Exercises the counting rules on idealised model output, without audio. */
class PhraseCounterTest {
    private val alphabet = ("\u0000ءابتثجحخدذرزسشصضطظعغفقكلمنهوي" + ArabicText.WORD_SEPARATOR).toCharArray()
    private val known = listOf(
        "سبحان الله", "سبحان الله وبحمده", "سبحان الله العظيم", "سبحان الله وبحمده سبحان الله العظيم",
        "الحمد لله", "الله أكبر", "لا إله إلا الله", "أستغفر الله", "أستغفر الله وأتوب إليه",
        "سبحان الله والحمد لله ولا إله إلا الله والله أكبر", "الله",
    )

    /** Letters exactly as the model writes them; '.' is a 0.4 s pause. */
    private fun count(target: String, spoken: String, sensitivity: Float = 0.5f, longer: Boolean = false, blanks: Int = 1): Int {
        val config = ListenerConfig(target, known, sensitivity, longer)
        val rivals = relatedPhrases(config)
        val counter = PhraseCounter(alphabet, listOf(target) + rivals, toleranceOf(sensitivity))
        val key = ArabicText.normalize(target).replace(" ", "")
        fun ok(h: Hit) = h.phrase == 0 || (longer && ArabicText.normalize(rivals[h.phrase - 1]).replace(" ", "").contains(key))
        var n = 0
        fun row(id: Int) { n += counter.accept(FloatArray(alphabet.size) { if (it == id) -0.05f else -9f }).count(::ok) }
        repeat(5) { row(0) }
        for (c in spoken) {
            if (c == '.') { repeat(10) { row(0) }; continue }
            row(alphabet.indexOf(if (c == ' ') ArabicText.WORD_SEPARATOR else c))
            repeat(blanks) { row(0) }
        }
        repeat(5) { row(0) }
        return n + counter.finish().count(::ok)
    }

    @Test fun fourInOneBreath() = assertEquals(4, count("أستغفر الله", "استغفر الله استغفر الله استغفر الله استغفر الله"))
    @Test fun fastWithoutGaps() = assertEquals(4, count("أستغفر الله", "استغفرللهاستغفرللهاستغفرللهاستغفرلله", blanks = 0))
    @Test fun hundredsStayExact() = assertEquals(700, count("سبحان الله", "سبحن الله ".repeat(700)))
    @Test fun uthmaniSpellingMatches() = assertEquals(2, count("سبحان الله", "سبحن الله.سبحان الله"))
    @Test fun anotherPhraseIsIgnored() = assertEquals(0, count("سبحان الله", "الحمد لله الله اكبر لا اله الا الله استغفر الله"))
    @Test fun incompleteIsIgnored() = assertEquals(0, count("سبحان الله", "سبحن.....سبحن....."))
    @Test fun incompleteLongPhraseIsIgnored() = assertEquals(0, count("سبحان الله وبحمده", "سبحن الله.....سبحن الله....."))
    @Test fun longerPhraseIsNotTheShorterOne() = assertEquals(0, count("سبحان الله", "سبحن الله وبحمده سبحن الله العظيم سبحن الله وبحمده"))
    @Test fun mixedShortAndLong() = assertEquals(2, count("سبحان الله", "سبحن الله سبحن الله وبحمده سبحن الله"))
    @Test fun longerFormsCountWhenAsked() = assertEquals(3, count("سبحان الله", "سبحن الله سبحن الله وبحمده سبحن الله العظيم", longer = true))
    @Test fun longPhraseCounts() = assertEquals(2, count("سبحان الله وبحمده", "سبحن الله وبحمده سبحن الله وبحمده"))
    @Test fun combinedTasbihIsItsOwnPhrase() = assertEquals(0, count("الحمد لله", "سبحن الله والحمد لله ولا اله الا الله والله اكبر"))
    @Test fun oneMisheardLetterStillCounts() = assertEquals(2, count("سبحان الله", "سبهن الله سبحن له"))
    @Test fun ordinarySpeechIsIgnored() = assertEquals(0, count("سبحان الله", "كيف حالك اليوم ان شاء الله تكون بخير وعافيه من الله"))
    @Test fun pauseInsidePhraseIsAllowed() = assertEquals(1, count("لا إله إلا الله", "لا اله..الا الله"))
}
