package com.joker.defthand.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

/**
 * 约定插件内访问版本目录的入口。
 *
 * build-logic 通过 settings 的 versionCatalogs 复用主工程版本目录，
 * 插件中统一用本扩展读取别名，避免硬编码版本号。
 *
 * @author Joker.X
 */
internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

/**
 * 按版本目录的插件别名应用插件。
 *
 * 插件 id 只在 `gradle/libs.versions.toml` 的 `[plugins]` 声明一次，
 * 约定插件中不再出现字符串形式的 id。
 *
 * @param alias 版本目录中的插件别名
 * @throws GradleException 别名未在版本目录声明时
 * @author Joker.X
 */
internal fun Project.applyCatalogPlugin(alias: String) {
    val plugin = libs.findPlugin(alias).orElse(null)?.get()
        ?: throw GradleException("版本目录缺少插件别名 $alias，请在 gradle/libs.versions.toml 的 [plugins] 中补充")
    pluginManager.apply(plugin.pluginId)
}
