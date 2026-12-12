plugins {
    // 录制域契约
    alias(libs.plugins.defthand.feature.api)

}

android {
    namespace = "com.joker.defthand.feature.record.api"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.core.datastore)
    implementation(projects.core.automation)
}
