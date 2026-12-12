plugins {
    // 示例域契约
    alias(libs.plugins.defthand.feature.api)
    alias(libs.plugins.defthand.android.library.room)
}

android {
    namespace = "com.joker.defthand.feature.demo.api"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.core.network)
}
