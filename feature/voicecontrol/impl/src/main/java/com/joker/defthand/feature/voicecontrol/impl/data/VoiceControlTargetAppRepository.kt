package com.joker.defthand.feature.voicecontrol.impl.data

import android.content.Context
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlTargetApp
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * 语音操控可选目标应用仓库。
 *
 * 复用 [AppInfoRepository] 的应用列表，过滤自身、无启动入口与不可用应用后按名称排序；
 * 名称与图标由本机重新解析，不持久化展示数据。
 *
 * @param context 应用上下文，用于查询可启动入口与当前包名
 * @author Joker.X
 */
@Singleton
internal class VoiceControlTargetAppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** 可作为小窗目标的应用列表。 */
    val targetApps: Flow<List<VoiceControlTargetApp>> = AppInfoRepository.appInfoMapFlow
        .map { appInfoMap -> filterTargetApps(appInfoMap.values) }
        .flowOn(Dispatchers.IO)
        .distinctUntilChanged()

    /**
     * 过滤并转换为目标应用列表。
     *
     * @param apps 已安装应用集合
     * @return 可启动且非自身的应用列表
     */
    private fun filterTargetApps(apps: Collection<AppInfo>): List<VoiceControlTargetApp> {
        val packageManager = context.packageManager
        val selfPackage = context.packageName
        return apps.asSequence()
            .filter { !it.hidden && it.id != selfPackage }
            .filter { app ->
                // 无启动入口的应用无法作为独立小窗目标。
                runCatching { packageManager.getLaunchIntentForPackage(app.id) != null }
                    .getOrDefault(false)
            }
            .sortedBy { it.name.lowercase() }
            .map { app -> VoiceControlTargetApp(packageName = app.id, name = app.name) }
            .toList()
    }
}
