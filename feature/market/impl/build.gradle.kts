plugins {
    // 市场域实现
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.market.impl"
}

dependencies {
    implementation(projects.feature.auth.api)
    implementation(projects.feature.record.api)
    implementation(projects.feature.rule.api)
}
