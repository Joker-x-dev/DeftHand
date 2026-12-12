plugins {
    // 基础工具层：日志、协程作用域、运行时上下文、存储与屏幕工具
    alias(libs.plugins.defthand.android.library)
}

android {
    namespace = "com.joker.defthand.core.foundation"
    resourcePrefix = "foundation_"
}

dependencies {
    // MMKV 键值存储
    api(libs.mmkv)
    // MMKV 中存储的复杂对象以 JSON 序列化
    api(libs.kotlinx.serialization.json)
    implementation(libs.androidx.annotation)
    // 日志门面
    api(libs.timber)
    implementation(libs.kotlinx.coroutines.core)
}
