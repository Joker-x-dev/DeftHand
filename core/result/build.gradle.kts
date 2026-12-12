plugins {
    // 结果类型与扩展：纯 Kotlin 逻辑，不依赖 Android 资源
    alias(libs.plugins.defthand.android.library)
}

android {
    namespace = "com.joker.defthand.core.result"
}

dependencies {
    // Result 扩展使用 Flow 组合
    implementation(libs.kotlinx.coroutines.core)
}
