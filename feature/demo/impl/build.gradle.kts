plugins {
    // 示例域实现
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.demo.impl"
}

dependencies {
    testImplementation(libs.kotlinx.coroutines.test)
    // 悬浮窗示例与首页共享工作模式图标
    implementation(projects.feature.main.api)
    implementation(projects.feature.user.api)
    // 小窗调试页直接调用特权显示能力
    implementation(projects.core.automation)
    // 小窗调试页复用生产的小窗会话与悬浮窗服务
    implementation(projects.feature.ai.impl)
}
