plugins {
    // 三方 SDK 封装：QQ 登录与友盟统计
    alias(libs.plugins.defthand.android.library)
    alias(libs.plugins.defthand.hilt)
}

android {
    namespace = "com.joker.defthand.core.sdk"
    resourcePrefix = "sdk_"

    buildTypes {
        debug {
            // 调试包开启统计日志
            buildConfigField("Boolean", "SDK_LOG", "true")
        }
        release {
            buildConfigField("Boolean", "SDK_LOG", "false")
        }
    }
}

dependencies {
    // 本地 QQ 登录 SDK
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar", "*.aar"))))
    implementation(libs.umeng.common)
    implementation(libs.umeng.asms)
    implementation(libs.umeng.apm)
    implementation(libs.kotlinx.coroutines.core)
}
