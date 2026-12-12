package com.joker.defthand.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Hilt 依赖注入约定。
 *
 * 应用 Hilt 与 KSP 插件并引入编译器，业务模块不再重复声明。
 *
 * @author Joker.X
 */
class HiltConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            applyCatalogPlugin("hilt")
            applyCatalogPlugin("ksp")

            dependencies {
                "implementation"(libs.findLibrary("hilt-android").get())
                "ksp"(libs.findLibrary("hilt-android-compiler").get())
            }
        }
    }
}
