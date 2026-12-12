plugins {
    // ViewModel 与列表状态基类
    alias(libs.plugins.defthand.android.library)
    alias(libs.plugins.defthand.hilt)
}

android {
    namespace = "com.joker.defthand.core.base"
    resourcePrefix = "base_"
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.result)
    implementation(projects.core.network)
    implementation(projects.core.navigation)
    implementation(projects.core.foundation)

    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.kotlinx.coroutines.core)
}
