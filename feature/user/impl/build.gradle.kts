plugins {
    // 用户域实现
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.user.impl"
}

dependencies {
    implementation(projects.core.sdk)
    implementation(projects.feature.auth.api)
    implementation(projects.feature.rule.api)
}
