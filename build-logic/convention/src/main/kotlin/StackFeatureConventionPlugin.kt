package com.joker.defthand.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * 装配层业务域约定。
 *
 * 一次性引入装配层所需的业务域模块，应用模块不再逐条声明 project 依赖。
 *
 * @author Joker.X
 */
class StackFeatureConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            dependencies {
                StackModules.feature.forEach { "implementation"(project(it)) }
            }
        }
    }
}
