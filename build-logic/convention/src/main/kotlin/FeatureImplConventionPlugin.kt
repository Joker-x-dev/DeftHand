package com.joker.defthand.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Feature 实现模块约定。
 *
 * 实现层需要 Compose、Hilt 与大部分 core 能力，因此在这里统一预置，
 * 各模块只补充跨域 api 依赖与业务专属三方库。
 *
 * @author Joker.X
 */
class FeatureImplConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            applyCatalogPlugin("defthand-android-library-compose")
            applyCatalogPlugin("defthand-hilt")
            applyCatalogPlugin("defthand-kotlin-serialization")

            // 实现层资源必须带域前缀，避免与其它模块同名冲突
            val resourcePrefix = path.substringAfterLast(':').let { "${it}_" }
            extensions.configure<LibraryExtension> {
                this.resourcePrefix = resourcePrefix
            }

            dependencies {
                // 自身契约模块：:feature:x:impl -> :feature:x:api
                val apiProjectPath = path.removeSuffix(":impl") + ":api"
                "api"(project(apiProjectPath))

                "implementation"(project(":core:foundation"))
                "implementation"(project(":core:model"))
                "implementation"(project(":core:navigation"))
                "implementation"(project(":core:state"))
                "implementation"(project(":core:base"))
                "implementation"(project(":core:result"))
                "implementation"(project(":core:network"))
                "implementation"(project(":core:ui"))
                "implementation"(project(":core:designsystem"))
                "implementation"(project(":core:resource"))
                "implementation"(project(":core:data"))
                "implementation"(project(":core:datastore"))

                "implementation"(libs.findLibrary("coui-ui").get())
                "implementation"(libs.findLibrary("coui-blur").get())
                "implementation"(libs.findLibrary("coui-preference").get())
                "implementation"(libs.findLibrary("androidx-lifecycle-runtime-compose").get())
                "implementation"(libs.findLibrary("androidx-lifecycle-viewmodel-compose").get())
                "implementation"(libs.findLibrary("hilt-lifecycle-viewmodel-compose").get())
                "implementation"(libs.findLibrary("androidx-navigation3-runtime").get())
                // 官方 navigation3-ui 曾传递提供 activity-compose，视图内置后由约定插件显式声明
                "implementation"(libs.findLibrary("androidx-activity-compose").get())
            }
        }
    }
}
