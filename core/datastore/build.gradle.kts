plugins {
    // 键值存储：设置与无障碍开关的本地持久化
    alias(libs.plugins.defthand.android.library)
    alias(libs.plugins.defthand.hilt)
    alias(libs.plugins.defthand.kotlin.serialization)
}

android {
    namespace = "com.joker.defthand.core.datastore"
    resourcePrefix = "datastore_"
}

dependencies {
    implementation(projects.core.foundation)
    implementation(projects.core.state)
    implementation(libs.kotlinx.serialization.json)
}
