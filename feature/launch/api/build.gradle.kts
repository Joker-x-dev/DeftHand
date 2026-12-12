plugins {
    // 引导域契约：引导页路由与引导状态存储
    alias(libs.plugins.defthand.feature.api)
}

android {
    namespace = "com.joker.defthand.feature.launch.api"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.core.datastore)
}
