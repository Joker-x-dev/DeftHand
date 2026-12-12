plugins {
    // 规则域契约：规则模型、选择器、快照、订阅与规则数据源
    alias(libs.plugins.defthand.feature.api)
    alias(libs.plugins.defthand.android.library.room)
}

android {
    namespace = "com.joker.defthand.feature.rule.api"
}

dependencies {
    implementation(projects.core.accessibility)
    implementation(projects.core.automation)
    implementation(projects.core.data)
    implementation(projects.core.datastore)
    implementation(projects.core.service)
    implementation(libs.json5)
    implementation(libs.exp4j)
    implementation(libs.kotlinx.atomicfu)
}
