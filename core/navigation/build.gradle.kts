plugins {
    // 导航运行时：路由契约、回退栈控制与结果回传
    alias(libs.plugins.defthand.android.library.compose)
    alias(libs.plugins.defthand.hilt)
    alias(libs.plugins.defthand.kotlin.serialization)
}

android {
    namespace = "com.joker.defthand.core.navigation"
    resourcePrefix = "navigation_"
}

dependencies {
    implementation(projects.core.network)
    implementation(projects.core.foundation)
    api(libs.androidx.navigation3.runtime)
    implementation(libs.mochi.navigation3)
}
