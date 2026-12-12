package com.joker.defthand.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Android 应用模块约定。
 *
 * 统一 SDK、Java 与 Kotlin 版本；包名、签名、ABI 拆分等应用级配置由 :app 自行声明。
 *
 * @author Joker.X
 */
class AndroidApplicationConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            applyCatalogPlugin("android-application")

            val defaults = readAndroidDefaults()

            extensions.configure<ApplicationExtension> {
                configureAndroidCommon(this, defaults)
                // 应用模块需要声明目标版本，运行时行为与 Play 上架均依赖该值；
                // targetSdk 使用主 API 级别（如 37.2 → 37），副级别仅用于编译 SDK。
                defaultConfig.targetSdk = defaults.targetSdk.apiLevel
            }

            configureKotlinCommon(defaults)
        }
    }
}
