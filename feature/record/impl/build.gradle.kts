plugins {
    // 录制域实现
    alias(libs.plugins.defthand.feature.impl)
    // 隐藏 API 重映射（输入注入）
    alias(libs.plugins.remap)
}

android {
    namespace = "com.joker.defthand.feature.record.impl"
}

dependencies {
    implementation(projects.core.service)
    implementation(projects.core.automation)
    remapApi(projects.hiddenApi)
    implementation(projects.core.accessibility)
    implementation(projects.core.permission)
    implementation(projects.feature.main.api)
    implementation(projects.feature.market.api)
    implementation(projects.feature.rule.api)
    implementation(projects.feature.user.api)
}
