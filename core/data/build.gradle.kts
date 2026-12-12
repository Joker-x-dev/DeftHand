plugins {
    // 通用数据层：字典、参数、应用信息、设置与更新
    alias(libs.plugins.defthand.android.library.compose)
    alias(libs.plugins.defthand.hilt)
    alias(libs.plugins.defthand.kotlin.serialization)
}

android {
    namespace = "com.joker.defthand.core.data"
    resourcePrefix = "data_"
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.network)
    implementation(projects.core.datastore)
    implementation(projects.core.state)
    implementation(projects.core.foundation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
}
