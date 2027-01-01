import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { alias(libs.plugins.kotlin.jvm) }

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    // The app supplies the Android build of ONNX Runtime; the API is identical.
    compileOnly(libs.ort.jvm)
    testImplementation(libs.ort.jvm)
    testImplementation(libs.junit)
}

tasks.test {
    maxHeapSize = "8g"
    // Set by CI after scripts/fetch-model.sh and tools/voice-eval/make_eval.py.
    systemProperty("asr.dir", rootProject.file("app/src/main/assets/asr").path)
    systemProperty("eval.dir", rootProject.file("eval-data").path)
    testLogging { showStandardStreams = true; events("passed", "failed", "skipped") }
    outputs.upToDateWhen { false }
}
