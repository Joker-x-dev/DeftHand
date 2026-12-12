plugins {
    // 导航运行时：路由契约、回退栈控制与结果回传
    alias(libs.plugins.defthand.android.library.compose)
    alias(libs.plugins.defthand.hilt)
    alias(libs.plugins.defthand.kotlin.serialization)
}

android {
    namespace = "com.joker.defthand.core.navigation"
    resourcePrefix = "navigation_"
}

dependencies {
    implementation(projects.core.network)
    implementation(projects.core.foundation)
    api(libs.androidx.navigation3.runtime)
    // 内置 COUI 转场版 NavDisplay 所需：预测返回、集合、圆角裁剪与生命周期
    implementation(libs.androidx.navigationevent.compose)
    implementation(libs.androidx.collection)
    implementation(libs.coui.squircle)
}
