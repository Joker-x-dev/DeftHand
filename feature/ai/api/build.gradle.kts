plugins {
    // AI 域契约
    alias(libs.plugins.defthand.feature.api)
    alias(libs.plugins.defthand.android.library.room)
}

android {
    namespace = "com.joker.defthand.feature.ai.api"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.core.datastore)
    implementation(projects.feature.record.api)
    implementation(projects.feature.rule.api)
}
