plugins {
    // 应用级 UI 状态：对话框、提示条、底部弹层
    alias(libs.plugins.defthand.android.library.compose)
    alias(libs.plugins.defthand.hilt)
    alias(libs.plugins.defthand.kotlin.serialization)
}

android {
    namespace = "com.joker.defthand.core.state"
    resourcePrefix = "state_"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(libs.kotlinx.coroutines.core)
    // 状态中引用 Miuix 弹层与提示条的默认配置
    implementation(libs.coui.ui)
}
