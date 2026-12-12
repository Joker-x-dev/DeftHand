plugins {
    // 前台服务与悬浮窗基座
    alias(libs.plugins.defthand.android.library.compose)
    alias(libs.plugins.defthand.hilt)
}

android {
    namespace = "com.joker.defthand.core.service"
    resourcePrefix = "service_"
}

dependencies {
    implementation(projects.core.automation)
    implementation(projects.core.designsystem)
    implementation(projects.core.foundation)
    implementation(projects.core.resource)
    implementation(projects.core.state)
    implementation(libs.coui.ui)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
}
