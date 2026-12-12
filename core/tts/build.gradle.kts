plugins {
    // 语音合成：端侧朗读控制
    alias(libs.plugins.defthand.android.library)
    alias(libs.plugins.defthand.hilt)
}

android {
    namespace = "com.joker.defthand.core.tts"
    resourcePrefix = "tts_"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(libs.kotlinx.coroutines.core)
}
