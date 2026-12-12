package com.joker.defthand.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * 装配层核心能力约定。
 *
 * 一次性引入装配层所需的核心能力模块，应用模块不再逐条声明 project 依赖。
 *
 * @author Joker.X
 */
class StackCoreConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            dependencies {
                StackModules.core.forEach { "implementation"(project(it)) }
            }
        }
    }
}
