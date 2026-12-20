plugins {
    // 通用 UI 组件：页面骨架、状态容器、列表与弹层封装
    alias(libs.plugins.defthand.android.library.compose)
    alias(libs.plugins.defthand.hilt)
}

android {
    namespace = "com.joker.defthand.core.ui"
    resourcePrefix = "ui_"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    // 自适应断点：窗口尺寸分级
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(projects.core.base)
    implementation(projects.core.designsystem)
    implementation(projects.core.navigation)
    implementation(projects.core.state)
    implementation(projects.core.resource)
    implementation(projects.core.foundation)
    implementation(projects.core.model)

    implementation(libs.coui.ui)
    implementation(libs.coui.blur)
    // 菜单与偏好组件（OverlayIconDropdownMenu / OverlayDropdownMenu / WindowIconDropdownMenu）
    implementation(libs.coui.preference)
    implementation(libs.coil.compose)
    implementation(libs.compose.shimmer)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.kotlinx.coroutines.core)
}
