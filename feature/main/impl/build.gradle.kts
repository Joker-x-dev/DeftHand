plugins {
    // 主框架实现：工作台容器、侧边栏与导航宿主
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.main.impl"
}

dependencies {
    implementation(projects.feature.ai.api)
    implementation(projects.feature.auth.api)
    implementation(projects.feature.launch.api)
    implementation(projects.feature.market.api)
    implementation(projects.feature.record.api)
    implementation(projects.feature.rule.api)
    implementation(projects.feature.system.api)
    implementation(projects.feature.user.api)
}
