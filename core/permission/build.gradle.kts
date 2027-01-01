plugins {
    // 能力与权限：能力定义、授权面板、运行时权限
    alias(libs.plugins.defthand.android.library.compose)
    alias(libs.plugins.defthand.hilt)
}

android {
    namespace = "com.joker.defthand.core.permission"
    resourcePrefix = "permission_"
}

dependencies {
    implementation(projects.core.accessibility)
    implementation(projects.core.automation)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.foundation)
    implementation(projects.core.resource)
    implementation(projects.core.state)
    implementation(projects.core.ui)
    implementation(libs.coui.ui)
    implementation(libs.coui.preference)
    // 运行时权限申请
    implementation(libs.xxpermissions)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
