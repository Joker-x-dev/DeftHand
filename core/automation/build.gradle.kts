plugins {
    // 自动化能力：特权通道、输入注入与提权状态
    alias(libs.plugins.defthand.android.library.compose)
    alias(libs.plugins.defthand.hilt)
    // 隐藏 API 编译期重映射
    alias(libs.plugins.remap)
}

android {
    namespace = "com.joker.defthand.core.automation"
    resourcePrefix = "automation_"

    defaultConfig {
        // 特权服务与无障碍服务通过 AIDL 通信
        buildFeatures {
            aidl = true
        }
    }
}

dependencies {
    implementation(projects.core.accessibility)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.foundation)
    implementation(projects.core.model)
    implementation(projects.core.state)
    implementation(libs.kotlinx.coroutines.core)
    // 特权运行时（Root / ADB / Shizuku 统一通道）
    // 特权运行时，业务模块通过自动化层直接使用其命令通道
    api(libs.priv.kit.core)
    // 隐藏 API 编译期 stub 与重映射
    remapApi(projects.hiddenApi)
    // Shizuku 提权通道
    implementation(libs.rikka.shizuku.api)
    implementation(libs.rikka.shizuku.provider)
}
