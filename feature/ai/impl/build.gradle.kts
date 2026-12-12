plugins {
    // AI 域实现：对话、Agent 运行时、模型管理与端侧推理
    alias(libs.plugins.defthand.feature.impl)
    // 端侧运行时读取设备与输入能力
    alias(libs.plugins.remap)
}

android {
    namespace = "com.joker.defthand.feature.ai.impl"
}

dependencies {
    implementation(projects.core.accessibility)
    implementation(projects.core.automation)
    implementation(projects.core.data)
    implementation(projects.core.permission)
    implementation(projects.core.service)
    implementation(projects.core.tts)
    implementation(projects.feature.record.api)
    implementation(projects.feature.rule.api)
    // 步骤截图与对话图片统一由公共图片查看页展示
    implementation(projects.feature.common.api)
    // 工具列表页的「管理权限」入口打开权限中心与高级权限页
    implementation(projects.feature.system.api)
    implementation(libs.lottie.compose)
    // 端侧 LLM 与文字识别
    implementation(libs.litertlm)
    implementation(libs.mlkit.text.recognition.chinese)
    implementation(libs.compose.shimmer)
    // 语音输入需要申请麦克风运行时权限
    implementation(libs.xxpermissions)
    implementation(libs.coil.compose)
    // 对话正文的 GFM 语法解析，流式渲染按块冻结已完成内容
    implementation(libs.intellij.markdown)
    // LaTeX 公式渲染：使用 RaTeX 原生核心库（MIT 许可，字体使用 SIL OFL）
    implementation(libs.ratex.android)
    implementation(libs.kotlinx.atomicfu)
    // 网页正文抓取：HTML 解析、正文与链接提取
    implementation(libs.jsoup)
    remapApi(projects.hiddenApi)
}
