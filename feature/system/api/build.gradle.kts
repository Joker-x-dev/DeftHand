plugins {
    // 系统域契约
    alias(libs.plugins.defthand.feature.api)

}

android {
    namespace = "com.joker.defthand.feature.system.api"
}

dependencies {
    implementation(projects.core.automation)
}
