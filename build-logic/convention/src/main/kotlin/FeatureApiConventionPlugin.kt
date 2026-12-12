package com.joker.defthand.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Feature 契约模块约定。
 *
 * 契约层只暴露模型、仓库、路由与数据源接口，因此预置导航与模型依赖，
 * 不引入 Compose、Hilt 与网络存储实现。
 *
 * @author Joker.X
 */
class FeatureApiConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            applyCatalogPlugin("defthand-android-library-compose")
            applyCatalogPlugin("defthand-kotlin-serialization")
            applyCatalogPlugin("defthand-hilt")

            dependencies {
                "api"(project(":core:model"))
                "api"(project(":core:navigation"))
                "api"(project(":core:state"))
                "api"(project(":core:result"))
                "api"(project(":core:base"))
                "api"(project(":core:network"))
                "implementation"(project(":core:foundation"))
                "implementation"(project(":core:ui"))
                "implementation"(project(":core:designsystem"))
                "implementation"(project(":core:resource"))
                "implementation"(libs.findLibrary("coui-ui").get())
                "implementation"(libs.findLibrary("coui-blur").get())
                "implementation"(libs.findLibrary("kotlinx-serialization-json").get())
            }
        }
    }
}
