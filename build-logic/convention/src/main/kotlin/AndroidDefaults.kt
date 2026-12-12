package com.joker.defthand.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/**
 * Android SDK 版本解析结果，支持主版本号与扩展副版本号（如 "37.2" → apiLevel=37, minor=2）。
 *
 * @param apiLevel 主 API 级别（始终存在）
 * @param minor 扩展副级别，无扩展时为 null
 * @author Joker.X
 */
internal data class AndroidSdkVersion(
    val apiLevel: Int,
    val minor: Int? = null,
) {
    /** 原始字符串形式，如 "37" 或 "37.2" */
    val raw: String get() = if (minor != null) "$apiLevel.$minor" else apiLevel.toString()
}

/**
 * Android 编译与 JVM 目标版本。
 *
 * 所有取值来自 `gradle/libs.versions.toml` 的 `[versions]`，
 * 升级 Android SDK 或 JDK 只需修改版本目录，模块与插件不出现版本字面量。
 *
 * @author Joker.X
 */
internal class AndroidDefaults(
    /** 编译期使用的 Android SDK 版本（如 "37.2"） */
    val compileSdk: AndroidSdkVersion,
    /** 应用支持的最低 Android 版本 */
    val minSdk: AndroidSdkVersion,
    /** 目标 Android 版本（Lint 与运行时使用主级别） */
    val targetSdk: AndroidSdkVersion,
    /** Java 源码与字节码兼容级别 */
    val javaVersion: JavaVersion,
    /** Kotlin 编译输出的 JVM 目标 */
    val jvmTarget: JvmTarget,
)

/**
 * 从版本目录读取 Android 与 JVM 版本。
 *
 * @return 强类型的版本配置
 * @throws GradleException 版本目录缺少对应条目时
 * @author Joker.X
 */
internal fun Project.readAndroidDefaults(): AndroidDefaults {
    val java = requiredVersion("javaVersion")
    return AndroidDefaults(
        compileSdk = parseSdkVersion(requiredVersion("compileSdk")),
        minSdk = parseSdkVersion(requiredVersion("minSdk")),
        targetSdk = parseSdkVersion(requiredVersion("targetSdk")),
        javaVersion = JavaVersion.toVersion(java),
        jvmTarget = JvmTarget.fromTarget(java),
    )
}

/**
 * 将版本目录中的 SDK 字符串（如 "37.2"、"26"）解析为主级别与可选副级别。
 *
 * @param version 版本目录中的 SDK 字符串
 * @return 解析后的 SDK 版本对象
 * @author Joker.X
 */
internal fun parseSdkVersion(version: String): AndroidSdkVersion {
    val parts = version.split('.')
    return AndroidSdkVersion(
        apiLevel = parts[0].toInt(),
        minor = parts.getOrNull(1)?.toIntOrNull(),
    )
}

/**
 * 读取版本目录中的版本号。
 *
 * @param alias 版本目录中的版本别名
 * @return 版本号文本
 * @throws GradleException 别名未在版本目录声明时
 * @author Joker.X
 */
private fun Project.requiredVersion(alias: String): String =
    libs.findVersion(alias).orElse(null)?.requiredVersion
        ?: throw GradleException("版本目录缺少 $alias，请在 gradle/libs.versions.toml 的 [versions] 中补充")
