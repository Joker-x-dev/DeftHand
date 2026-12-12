plugins {
    // 主框架契约
    alias(libs.plugins.defthand.feature.api)

}

android {
    namespace = "com.joker.defthand.feature.main.api"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.feature.ai.api)
    implementation(projects.feature.market.api)
    implementation(projects.feature.record.api)
}
