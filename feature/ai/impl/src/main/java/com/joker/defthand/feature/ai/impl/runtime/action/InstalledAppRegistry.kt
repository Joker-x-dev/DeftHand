package com.joker.defthand.feature.ai.impl.runtime.action

import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.model.entity.AppInfo

/**
 * 已安装应用注册表（应用名 → 包名）。
 *
 * 映射取自 [AppInfoRepository] 的进程级应用列表，该列表在应用列表授权、安装、更新与卸载后都会刷新，
 * 因此授权完成后无需重启应用即可解析到新出现的应用。仓库列表尚未完成首次枚举时退回一次性直接枚举，
 * 避免启动早期的首个任务因列表为空而无法按名称启动应用。
 *
 * @author Joker.X
 */
object InstalledAppRegistry {

    /** 最近一次构建缓存所用的仓库快照，快照引用变化表示应用列表已刷新。 */
    @Volatile
    private var sourceSnapshot: Map<String, AppInfo>? = null

    /** 应用名（小写）到包名的缓存映射。 */
    @Volatile
    private var labelToPackage: Map<String, String> = emptyMap()

    /**
     * 构建或获取「应用名 → 包名」缓存。
     *
     * 仓库快照未变化时复用既有映射；快照变化时按新列表重建，使授权与安装变化即时生效。
     *
     * @return 小写应用名到包名的映射
     * @author Joker.X
     */
    private fun cache(): Map<String, String> {
        val source = AppInfoRepository.appInfoMapFlow.value
        // 仓库尚未完成首次枚举：本轮直接枚举，避免按名称解析全部落空。
        if (source.isEmpty()) return enumerateInstalledApps()
        if (source === sourceSnapshot) return labelToPackage
        synchronized(this) {
            if (source === sourceSnapshot) return labelToPackage
            val map = HashMap<String, String>(source.size)
            source.values.forEach { app ->
                val label = app.name.trim().lowercase()
                if (label.isEmpty()) return@forEach
                val existingId = map[label]
                // 同名记录优先保留可启动的应用，避免系统组件覆盖用户实际可见的应用。
                if (existingId == null || (source[existingId]?.hidden == true && !app.hidden)) {
                    map[label] = app.id
                }
            }
            sourceSnapshot = source
            labelToPackage = map
            return map
        }
    }

    /**
     * 按应用名解析包名（忽略大小写，精确匹配）。
     *
     * @param label 应用名称
     * @return 匹配到的包名，未匹配时为 null
     * @author Joker.X
     */
    fun resolve(label: String): String? {
        val query = label.trim().lowercase()
        if (query.isEmpty()) return null
        cache()[query]?.let { return it }
        // 仓库仍判定为受限说明映射不完整：未命中时直接枚举一次，
        // 覆盖「授权已完成但列表刷新尚未落地」的窗口，避免首个任务启动应用失败。
        if (!AppInfoRepository.appListRestrictedFlow.value) return null
        return enumerateInstalledApps()[query]
    }

    /**
     * 预热缓存，供生成计划阶段提前构建，避免执行时首次解析变慢。
     *
     * @author Joker.X
     */
    fun warmUp() {
        cache()
    }

    /**
     * 直接枚举已安装应用的兜底映射。
     *
     * 仅在仓库列表尚未就绪时使用；枚举结果不进入缓存，仓库就绪后自动改用仓库快照。
     *
     * @return 小写应用名到包名的映射
     * @author Joker.X
     */
    private fun enumerateInstalledApps(): Map<String, String> {
        val packageManager = AppRuntimeContext.application.packageManager
        return runCatching {
            packageManager.getInstalledApplications(0)
                .mapNotNull { app ->
                    val label = runCatching {
                        packageManager.getApplicationLabel(app).toString()
                    }.getOrNull()?.trim()
                    if (label.isNullOrEmpty()) null else label.lowercase() to app.packageName
                }
                .toMap()
        }.getOrDefault(emptyMap())
    }
}
