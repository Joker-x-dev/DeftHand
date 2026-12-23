plugins {
    // 规则域实现：规则引擎、编辑器、快照与规则页面
    alias(libs.plugins.defthand.feature.impl)
    // 规则引擎读取无障碍节点与服务窗口
    alias(libs.plugins.remap)
}

android {
    namespace = "com.joker.defthand.feature.rule.impl"
}

dependencies {
    implementation(projects.core.accessibility)
    implementation(libs.kotlinx.atomicfu)
    implementation(libs.json5)
    implementation(libs.exp4j)
    implementation(projects.core.automation)
    implementation(projects.core.permission)
    implementation(projects.core.service)
    implementation(projects.feature.ai.api)
    implementation(projects.feature.main.api)
    implementation(projects.feature.market.api)
    implementation(projects.feature.user.api)
    remapApi(projects.hiddenApi)
    testImplementation(libs.kotlinx.coroutines.test)
}
