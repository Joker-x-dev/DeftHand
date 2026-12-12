plugins {
    // 用户域契约
    alias(libs.plugins.defthand.feature.api)
}

android {
    namespace = "com.joker.defthand.feature.user.api"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.core.datastore)
    implementation(projects.feature.auth.api)
}
