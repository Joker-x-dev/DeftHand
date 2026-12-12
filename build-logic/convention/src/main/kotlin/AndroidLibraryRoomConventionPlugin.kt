package com.joker.defthand.buildlogic

import androidx.room.gradle.RoomExtension
import com.google.devtools.ksp.gradle.KspExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Room 库模块约定。
 *
 * 应用 Room 与 KSP 插件，开启 Kotlin 代码生成并把 schema 目录固定到模块内，
 * 每个持有数据库的模块各自维护自己的 schema。
 *
 * @author Joker.X
 */
class AndroidLibraryRoomConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            applyCatalogPlugin("defthand-android-library")
            applyCatalogPlugin("room")
            applyCatalogPlugin("ksp")

            extensions.configure<KspExtension> {
                arg("room.generateKotlin", "true")
            }

            extensions.configure<RoomExtension> {
                schemaDirectory("$projectDir/schemas")
            }

            dependencies {
                "implementation"(libs.findLibrary("androidx-room-runtime").get())
                "implementation"(libs.findLibrary("androidx-room-ktx").get())
                "ksp"(libs.findLibrary("androidx-room-compiler").get())
            }
        }
    }
}
