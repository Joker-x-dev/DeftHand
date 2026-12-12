plugins {
    // 认证域实现
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.auth.impl"
}

dependencies {
    implementation(projects.core.sdk)
    implementation(projects.feature.common.api)
    implementation(projects.feature.user.api)
}
