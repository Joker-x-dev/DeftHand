package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.util.isValidActivityId
import com.joker.defthand.feature.rule.api.util.isValidAppId

/**
 * 规则组排除配置。
 *
 * 文本以空行分隔，`!包名` 表示强制启用该应用，`包名` 表示排除该应用，
 * `包名/界面名` 表示排除该界面。
 *
 * @param appIds 应用包名到是否排除的映射
 * @param activityIds 排除的「应用包名 to 界面名」集合
 * @author Joker.X
 */
data class ExcludeData(
    val appIds: Map<String, Boolean>,
    val activityIds: Set<Pair<String, String>>,
) {
    /** 被排除的应用包名。 */
    val excludeAppIds = appIds.entries.filter { it.value }.map { it.key }.toHashSet()

    /** 被强制启用的应用包名。 */
    val includeAppIds = appIds.entries.filter { !it.value }.map { it.key }.toHashSet()

    /**
     * 序列化为排除配置文本。
     *
     * @param appId 指定应用时只输出该应用的界面排除项
     * @return 排除配置文本
     * @author Joker.X
     */
    fun stringify(appId: String? = null): String {
        return if (appId != null) {
            activityIds.filter { it.first == appId }.map { it.second }.sorted()
                .joinToString("\n\n")
        } else {
            (appIds.entries.map { entry ->
                if (entry.value) entry.key else "!${entry.key}"
            } + activityIds.map { entry -> "${entry.first}/${entry.second}" })
                .sorted()
                .joinToString("\n\n")
        }
    }

    /**
     * 清除指定应用的排除配置。
     *
     * @param appId 应用包名
     * @return 清除后的排除配置
     * @author Joker.X
     */
    fun clear(appId: String): ExcludeData = copy(appIds = appIds.toMutableMap().apply { remove(appId) })

    /**
     * 切换应用或界面的排除状态。
     *
     * @param appId 应用包名
     * @param activityId 界面名，为空时切换应用整体状态
     * @return 切换后的排除配置
     * @author Joker.X
     */
    fun switch(appId: String, activityId: String? = null): ExcludeData {
        return if (activityId == null) {
            copy(
                appIds = appIds.toMutableMap().apply {
                    if (get(appId) != false) set(appId, false) else set(appId, true)
                },
            )
        } else {
            copy(
                activityIds = activityIds.toMutableSet().apply {
                    val entry = appId to activityId
                    if (contains(entry)) remove(entry) else add(entry)
                },
            )
        }
    }

    companion object {
        /** 空排除配置。 */
        private val empty = ExcludeData(emptyMap(), emptySet())

        /**
         * 解析排除配置文本。
         *
         * @param exclude 排除配置文本
         * @return 排除配置
         * @author Joker.X
         */
        fun parse(exclude: String?): ExcludeData {
            if (exclude.isNullOrBlank()) return empty
            val appIds = HashMap<String, Boolean>()
            val activityIds = HashSet<Pair<String, String>>()
            exclude.split('\n').filter { it.isNotBlank() }.forEach { value ->
                if (value[0] == '!') {
                    val appId = value.substring(1)
                    if (appId.isValidAppId()) appIds[appId] = false
                } else {
                    val parts = value.split('/', limit = 2)
                    val appId = parts[0]
                    if (appId.isValidAppId()) {
                        val activityId = parts.getOrNull(1)
                        if (activityId != null) {
                            if (activityId.isValidActivityId()) activityIds.add(appId to activityId)
                        } else {
                            appIds[appId] = true
                        }
                    }
                }
            }
            return ExcludeData(appIds = appIds, activityIds = activityIds)
        }

        /**
         * 解析单个应用的界面排除配置。
         *
         * @param exclude 界面排除配置文本
         * @param appId 应用包名
         * @return 排除配置
         * @author Joker.X
         */
        fun parse(exclude: String?, appId: String): ExcludeData {
            if (exclude.isNullOrBlank()) return empty
            return parse(exclude.split('\n').joinToString("\n") { "$appId/$it" })
        }
    }
}
