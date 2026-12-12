plugins {
    // 设计系统：颜色、排版、形状、间距令牌与基础组件
    alias(libs.plugins.defthand.android.library.compose)
}

android {
    namespace = "com.joker.defthand.core.designsystem"
    resourcePrefix = "designsystem_"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.core.resource)
    implementation(libs.coui.ui)
}
