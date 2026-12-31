package org.alwird.daily.counter

import android.content.Context
import org.alwird.engine.AcousticModel
import org.alwird.engine.OnnxCtcModel

/** The one place that chooses the speech model. Return another [AcousticModel] here to replace the engine. */
class SpeechModel(private val context: Context) {
    private var loaded: AcousticModel? = null

    @Synchronized fun get(): AcousticModel = loaded ?: OnnxCtcModel(
        modelBytes = context.assets.open("asr/model.int8.onnx").use { it.readBytes() },
        tokens = context.assets.open("asr/tokens.txt").bufferedReader().use { it.readText() },
        threads = 2,
    ).also { loaded = it }
}
