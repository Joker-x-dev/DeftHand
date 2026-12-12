plugins {
    // 纯资源模块：只放公共字符串、图标与插图，不含 Kotlin 代码
    alias(libs.plugins.defthand.android.library)
}

android {
    namespace = "com.joker.defthand.core.resource"
}
