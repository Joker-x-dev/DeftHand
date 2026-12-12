plugins {
    // 引导域实现：首次启动引导页
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.launch.impl"
}

dependencies {
    // 引导页动画
    implementation(libs.lottie.compose)
}
