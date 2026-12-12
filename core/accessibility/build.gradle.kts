plugins {
    // 无障碍能力：服务连接、节点读取、手势与窗口宿主
    alias(libs.plugins.defthand.android.library)
    alias(libs.plugins.defthand.hilt)
    alias(libs.plugins.defthand.kotlin.serialization)
}

android {
    namespace = "com.joker.defthand.core.accessibility"
    resourcePrefix = "accessibility_"
}

dependencies {
    // 原子引用：服务连接状态并发读写
    implementation(libs.kotlinx.atomicfu)
    implementation(projects.core.data)
    implementation(projects.core.foundation)
    implementation(projects.core.model)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.atomicfu)
}
