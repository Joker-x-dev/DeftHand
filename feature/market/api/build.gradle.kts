plugins {
    // 市场域契约
    alias(libs.plugins.defthand.feature.api)

}

android {
    namespace = "com.joker.defthand.feature.market.api"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.core.datastore)
    implementation(projects.feature.auth.api)
    implementation(projects.feature.record.api)
    implementation(projects.feature.rule.api)
    implementation(libs.coui.preference)
}
