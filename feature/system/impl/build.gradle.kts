plugins {
    // 系统域实现
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.system.impl"
}

dependencies {
    implementation(projects.core.accessibility)
    implementation(projects.core.automation)
    implementation(projects.core.permission)
    implementation(projects.core.service)
    implementation(projects.feature.common.api)
    // 设置页调试入口跳转输入区形态示例
    implementation(projects.feature.demo.api)
    implementation(projects.feature.launch.api)
    // 权限检测使用 ContextCompat、NotificationManagerCompat 与 LocationManagerCompat
    implementation(libs.androidx.core.ktx)
    implementation(libs.coui.preference)
}
