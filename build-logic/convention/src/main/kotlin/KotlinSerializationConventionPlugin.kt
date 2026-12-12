package com.joker.defthand.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Kotlin 序列化约定。
 *
 * 应用序列化编译器插件，供路由与网络模型使用。
 *
 * @author Joker.X
 */
class KotlinSerializationConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            applyCatalogPlugin("kotlin-serialization")
        }
    }
}
