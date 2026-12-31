package org.alwird.engine

/** Result of the optional voice calibration. */
data class CalibrationResult(
    val expected: Int,
    /** Best sensitivity, or null when no setting counted correctly. */
    val sensitivity: Float?,
    val closestCount: Int,
    val heard: String,
)

/** Finds the strictest comfortable sensitivity that counts a known number of repetitions correctly. */
object Calibration {
    private val steps = listOf(0f, 0.15f, 0.3f, 0.45f, 0.6f, 0.75f, 0.9f, 1f)

    fun run(model: AcousticModel, samples: FloatArray, config: ListenerConfig, expected: Int): CalibrationResult {
        var heard = ""
        val counts = steps.map { s ->
            val listener = DhikrListener(model, config.copy(sensitivity = s))
            val n = listener.accept(samples).size + listener.finish().size
            heard = listener.heard
            n
        }
        val good = steps.filterIndexed { i, _ -> counts[i] == expected }
        val pick = when {
            good.isEmpty() -> null
            0.45f in good -> 0.5f
            // Otherwise the setting closest to the middle of the slider, with a little headroom.
            else -> good.minBy { kotlin.math.abs(it - 0.5f) }.let { if (it > 0.5f) (it + 0.05f).coerceAtMost(1f) else it }
        }
        return CalibrationResult(expected, pick, counts.minBy { kotlin.math.abs(it - expected) }, heard)
    }
}
