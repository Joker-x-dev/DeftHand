package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 应用存储占用。
 *
 * @param packageName 包名
 * @param appBytes 安装包字节数
 * @param dataBytes 应用数据字节数
 * @param cacheBytes 缓存字节数
 * @author Joker.X
 */
internal data class AgentStorageUsage(
    val packageName: String,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
) {

    /** 应用、数据与缓存合计字节数。 */
    val totalBytes: Long
        get() = appBytes + dataBytes + cacheBytes
}

/**
 * 应用存储排行命令与解析。
 *
 * 系统磁盘统计输出包含包名、安装包大小、数据大小与缓存大小四行 JSON 数组，
 * 四个数组按同一顺序对应同一批包名。任一数组缺失或长度不一致时判定结果不可用，
 * 不返回可能错位的占用数据。
 *
 * @author Joker.X
 */
internal object AgentStorageUsageContract {

    /** 磁盘统计输出上限。 */
    private const val MAX_OUTPUT_BYTES = 2 * 1024 * 1024

    /** 包名列前缀。 */
    private const val PACKAGE_NAMES_PREFIX = "Package Names:"

    /** 安装包大小列前缀。 */
    private const val APP_SIZES_PREFIX = "App Sizes:"

    /** 数据大小列前缀。 */
    private const val DATA_SIZES_PREFIX = "App Data Sizes:"

    /** 缓存大小列前缀。 */
    private const val CACHE_SIZES_PREFIX = "Cache Sizes:"

    /** 磁盘统计命令。 */
    val command: AgentPrivilegeCommand.Program = AgentPrivilegeCommand.program(
        executable = "/system/bin/dumpsys",
        arguments = listOf("diskstats"),
        maxOutputBytes = MAX_OUTPUT_BYTES,
    )

    /**
     * 解析应用存储排行。
     *
     * @param output 命令输出
     * @param limit 返回数量上限
     * @return 按合计占用倒序的列表，统计行缺失或长度不一致时为 null
     * @author Joker.X
     */
    fun parse(output: AgentPrivilegeOutput, limit: Int): List<AgentStorageUsage>? {
        val packages = parseStringArray(output, PACKAGE_NAMES_PREFIX) ?: return null
        val appSizes = parseLongArray(output, APP_SIZES_PREFIX) ?: return null
        val dataSizes = parseLongArray(output, DATA_SIZES_PREFIX) ?: return null
        val cacheSizes = parseLongArray(output, CACHE_SIZES_PREFIX) ?: return null
        if (appSizes.size != packages.size) return null
        if (dataSizes.size != packages.size) return null
        if (cacheSizes.size != packages.size) return null
        return packages.indices
            .mapNotNull { index ->
                val packageName = packages[index]
                if (packageName.isBlank()) return@mapNotNull null
                AgentStorageUsage(
                    packageName = packageName,
                    appBytes = appSizes[index],
                    dataBytes = dataSizes[index],
                    cacheBytes = cacheSizes[index],
                )
            }
            .sortedByDescending(AgentStorageUsage::totalBytes)
            .take(limit.coerceIn(1, 30))
    }

    /**
     * 解析字符串数组行。
     *
     * @param output 命令输出
     * @param prefix 行前缀
     * @return 字符串列表，行缺失或不是数组时为 null
     * @author Joker.X
     */
    private fun parseStringArray(output: AgentPrivilegeOutput, prefix: String): List<String>? {
        val array = parseArray(output, prefix) ?: return null
        return array.mapNotNull { element -> (element as? JsonPrimitive)?.content }
    }

    /**
     * 解析长整数数组行。
     *
     * @param output 命令输出
     * @param prefix 行前缀
     * @return 整数列表，行缺失或元素不是整数时为 null
     * @author Joker.X
     */
    private fun parseLongArray(output: AgentPrivilegeOutput, prefix: String): List<Long>? {
        val array = parseArray(output, prefix) ?: return null
        return array.map { element ->
            element.jsonPrimitive.content.toLongOrNull() ?: return null
        }
    }

    /**
     * 解析 JSON 数组行。
     *
     * @param output 命令输出
     * @param prefix 行前缀
     * @return 数组，行缺失或不是合法数组时为 null
     * @author Joker.X
     */
    private fun parseArray(output: AgentPrivilegeOutput, prefix: String): JsonArray? {
        val line = output.stdout.lineSequence().firstOrNull { text -> text.startsWith(prefix) }
            ?: return null
        val payload = line.substring(prefix.length).trim()
        return runCatching { Json.parseToJsonElement(payload) as? JsonArray }.getOrNull()
    }
}
