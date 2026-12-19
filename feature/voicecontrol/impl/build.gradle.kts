plugins {
    // 语音操控域实现
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.voicecontrol.impl"
}

dependencies {
    // 读取无障碍、特权服务与屏幕会话运行状态
    implementation(projects.core.automation)
    // 无障碍手势、节点与文本输入
    implementation(projects.core.accessibility)
    implementation(projects.core.data)
    // 读取应用前后台状态与悬浮窗共享状态
    implementation(projects.core.service)
    // 权限与高级权限入口复用系统域契约
    implementation(projects.feature.system.api)
    // 共享自动化能力契约，语音模块不依赖 AI 实现层
    implementation(projects.feature.ai.api)
    // 协议脚本宿主与 WebRTC 媒体引擎
    implementation(libs.quickjs.android)
    implementation(libs.webrtc.android)
    // JVM 单元测试使用的 org.json 实现
    testImplementation(libs.org.json)
}
