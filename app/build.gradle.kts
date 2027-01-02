import com.android.build.api.variant.FilterConfiguration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

plugins {
    // Android 应用约定插件：统一 SDK 与 JVM 版本
    alias(libs.plugins.defthand.android.application)
    // Compose 编译插件
    alias(libs.plugins.kotlin.compose)
    // Kotlin 序列化插件
    alias(libs.plugins.kotlin.serialization)
    // Hilt 依赖注入插件
    alias(libs.plugins.hilt)
    // KSP 注解处理插件
    alias(libs.plugins.ksp)
    // 隐藏 API 编译期重映射插件
    alias(libs.plugins.remap)
    // 装配层依赖：核心能力与业务域由约定插件统一引入
    alias(libs.plugins.defthand.stack.core)
    alias(libs.plugins.defthand.stack.feature)
}

/** APK 文件名使用的单次构建时间。 */
val buildTimestamp: String = LocalDateTime.now()
    .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))

android {
    // 应用包名（影响最终安装包的 namespace）
    // https://developer.android.com/jetpack/androidx/versions?hl=zh-cn
    namespace = "com.joker.defthand"

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // 最终安装包 ID
        applicationId = "com.joker.defthand"
        // 递增的内部版本号（YYMMDDNN）
        versionCode = 26122901
        // 显示给用户的版本名称
        versionName = "1.0.0-beta.4"

        // 仅包括中文和英文必要的语言资源
        androidResources {
            // 仅保留常用语种以减小包体
            @Suppress("UnstableApiUsage")
            localeFilters += listOf("zh", "en")
        }
    }

    // ABI 分包配置 - 一次性打包多个架构版本
    splits {
        abi {
            // 启用 ABI 分包
            isEnable = true
            // 重置默认列表
            reset()
            // 包含的架构：32位和64位 ARM
            include("armeabi-v7a", "arm64-v8a")
            // 是否生成通用 APK（包含所有架构）
            // 设置为 true 会额外生成一个包含所有架构的 APK
            isUniversalApk = false
        }
    }

    // 签名配置
    signingConfigs {
        // 通用签名配置
        // 如果你的项目需要获取 MD5 或 SHA-1 签名值来做类似三方集成（如微信/支付宝）
        // 完善以下配置并在 buildTypes 中解除注释后项目中执行命令 ./gradlew signingReport 来获取签名信息
        create("common") {
            // 签名文件路径
            storeFile = file("joker_open_key.keystore")
            // 密钥别名
            keyAlias = "joker_open_key"
            // 密钥密码
            keyPassword = "joker123456"
            // 签名文件密码
            storePassword = "joker123456"

            // 启用所有签名方案以确保最大兼容性
            // JAR 签名 (Android 1.0+)
            enableV1Signing = true
            // APK 签名 v2 (Android 7.0+)
            enableV2Signing = true
            // APK 签名 v3 (Android 9.0+)
            enableV3Signing = true
            // APK 签名 v4 (Android 11.0+)
            enableV4Signing = true
        }
    }

    buildTypes {
        // debug 构建类型
        debug {
            // debug 模式下的签名配置（默认使用 debug 签名）
            // signingConfig = signingConfigs.getByName("common")
            // debug 模式下包名后缀
            applicationIdSuffix = ".debug"
        }

        // release 构建类型
        release {
            // 是否启用代码压缩
            isMinifyEnabled = true
            // 是否启用资源压缩
            isShrinkResources = true
            // 正式发布模式下的签名配置（配置完 common 签名配置后，取消注释以下行）
            // signingConfig = signingConfigs.getByName("common")
            // 混淆规则文件
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("common")
        }
    }

    packaging {
        jniLibs {
            // priv-kit 在 Android 10 以下要求 native 库以 legacy 方式打包
            useLegacyPackaging = true
        }
    }

    buildFeatures {
        // 开启 Compose 支持
        compose = true
        // 开启 AIDL 支持，提权用户服务通过 AIDL 与 Shizuku 进程通信
        aidl = true
    }
}

androidComponents {
    onVariants(selector().all()) { variant ->
        variant.outputs.forEach { output ->
            // ABI 标识用于区分分包产物，未启用 ABI 分包时使用 universal。
            val abiName = output.filters
                .firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }
                ?.identifier
                ?: "universal"
            val apkFileName = listOf(
                "DeftHand",
                output.versionName.get(),
                output.versionCode.get().toString(),
                buildTimestamp,
                abiName,
                variant.buildType,
            ).joinToString(separator = "-") + ".apk"

            output.outputFileName.set(apkFileName)
        }
    }
}

dependencies {
    // ── 隐藏 API ──
    // 编译期 stub：仅参与编译，不进入运行时产物
    remapApi(projects.hiddenApi)
    // 运行时黑名单豁免
    implementation(libs.lsposed.hiddenapibypass)

    // ── AndroidX 与 Compose ──
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)

    // ── 导航 ──
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.mochi.navigation3)

    // ── 主题与页面录制 ──
    implementation(libs.coui.ui)
    implementation(libs.coui.blur)
    // 使用宿主主题桥接，避免默认调色器与 COUI 的 MaterialKolor 版本冲突。
    implementation(libs.mochi.material3)

    // ── 日志 ──
    implementation(libs.timber)

    // ── 依赖注入 ──
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)

    // ── 数据库：应用级数据库与迁移由本模块装配 ──
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // ── 调试工具 ──
    debugImplementation(libs.leakcanary.android)
    debugImplementation(libs.logcat)
    debugImplementation(libs.custom.activity.on.crash)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // ── 测试 ──
    testImplementation(libs.junit)
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.androidx.room.testing)
    kspTest(libs.androidx.room.compiler)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(libs.androidx.room.testing)
    kspAndroidTest(libs.hilt.android.compiler)
    kspAndroidTest(libs.androidx.room.compiler)
}
