package com.joker.defthand.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Android 库模块约定。
 *
 * 统一 SDK、Java 与 Kotlin 版本，并把单元测试依赖收敛到一处，
 * 各模块只声明自身的业务依赖。
 *
 * @author Joker.X
 */
class AndroidLibraryConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            applyCatalogPlugin("android-library")

            val defaults = readAndroidDefaults()

            extensions.configure<LibraryExtension> {
                configureAndroidCommon(this, defaults)
            }

            configureKotlinCommon(defaults)

            dependencies {
                "testImplementation"(libs.findLibrary("junit").get())
                "testImplementation"("org.jetbrains.kotlin:kotlin-test-junit:${libs.findVersion("kotlin").get().requiredVersion}")
            }
        }
    }
}
