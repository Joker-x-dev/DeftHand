package com.joker.defthand.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * 应用模块与库模块共用的 Android 配置。
 *
 * 统一 SDK 版本、Java 兼容级别、BuildConfig 开关与测试入口，
 * 各约定插件只补充自身特有的配置。
 *
 * @param common 应用或库模块的 Android 扩展
 * @param defaults 版本目录提供的编译配置
 * @author Joker.X
 */
internal fun configureAndroidCommon(
    common: CommonExtension,
    defaults: AndroidDefaults,
) {
    // 支持扩展 SDK（如 37.2）：主级别写入 compileSdk，副级别写入 compileSdkMinor
    common.compileSdk = defaults.compileSdk.apiLevel
    if (defaults.compileSdk.minor != null) {
        common.compileSdkMinor = defaults.compileSdk.minor
    }
    common.defaultConfig.minSdk = defaults.minSdk.apiLevel
    common.compileOptions.sourceCompatibility = defaults.javaVersion
    common.compileOptions.targetCompatibility = defaults.javaVersion
    common.buildFeatures.buildConfig = true
    common.lint.targetSdk = defaults.targetSdk.apiLevel
}

/**
 * 应用 Kotlin 编译参数。
 *
 * 只读状态流、无障碍事件过滤与协程预览 API 需要在所有模块开启对应语言特性，
 * 集中在此处避免各模块重复声明。
 *
 * @param defaults 版本目录提供的编译配置
 * @author Joker.X
 */
internal fun Project.configureKotlinCommon(defaults: AndroidDefaults) {
    extensions.configure<KotlinAndroidProjectExtension> {
        compilerOptions {
            jvmTarget.set(defaults.jvmTarget)
            // 只读 StateFlow 使用显式 backing field 语法
            freeCompilerArgs.add("-XXLanguage:+ExplicitBackingFields")
            // 无障碍事件过滤使用契约实现智能转换
            freeCompilerArgs.add("-opt-in=kotlin.contracts.ExperimentalContracts")
            // 协程 Flow 的节流与去抖预览 API
            freeCompilerArgs.add("-opt-in=kotlinx.coroutines.FlowPreview")
            freeCompilerArgs.add("-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi")
        }
    }
}
