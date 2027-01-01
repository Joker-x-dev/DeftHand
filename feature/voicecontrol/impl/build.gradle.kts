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
    implementation(projects.core.permission)
    // 无障碍手势、节点与文本输入
    implementation(projects.core.accessibility)
    implementation(projects.core.data)
    // 读取应用前后台状态与悬浮窗共享状态
    implementation(projects.core.service)
    // 权限与高级权限入口复用系统域契约
    implementation(projects.feature.system.api)
    // 共享自动化能力契约，语音模块不依赖 AI 实现层
    implementation(projects.feature.ai.api)
    // WebRTC 原生媒体引擎：屏幕/麦克风采集、H.264 编解码与 DataChannel 协议事件传输
    implementation(libs.webrtc.android)
    // JVM 单元测试的真实 org.json 实现：Android 运行时使用系统内置 org.json，测试桩会抛出 "not mocked"
    testImplementation(libs.org.json)
    // JVM 单元测试使用的协程测试与虚拟时间调度
    testImplementation(libs.kotlinx.coroutines.test)
}
