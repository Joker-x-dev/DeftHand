plugins {
    // 友盟统计 SDK 封装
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
    implementation(libs.umeng.common)
    implementation(libs.umeng.asms)
    implementation(libs.umeng.apm)
}
