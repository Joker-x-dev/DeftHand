package com.joker.defthand.feature.rule.impl.service

import android.os.Build
import com.joker.defthand.feature.rule.impl.R as RuleImplRes
import com.joker.defthand.feature.rule.impl.runtime.engine.RuleRuntimeStatus
import com.joker.defthand.feature.rule.impl.runtime.engine.RuleRuntimeStatusSource
import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.feature.rule.impl.runtime.engine.rulePermissionMode
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 规则服务快捷开关磁贴。
 *
 * 通知栏磁贴只切换「规则服务开关」这一用户意图，与首页悬浮按钮共用同一份状态；
 * 所选通道未就绪时显示暂停提示，用户仍可关闭总开关。
 *
 * @author Joker.X
 */
class RuleTileService : TileService() {

    /** 磁贴存活期间的状态收集作用域。 */
    private val serviceScope = MainScope()

    /** 仅展开快捷设置时保留订阅。 */
    private var listeningJob: Job? = null

    /** 展开时同步所选通道、规则开关与缺失能力。 */
    override fun onStartListening() {
        super.onStartListening()
        listeningJob?.cancel()
        listeningJob = serviceScope.launch {
            RuleRuntimeStatusSource.status.collect { updateTile(it) }
        }
    }

    /** 已开启时始终允许关闭，启动时即时复核所选模式的必需能力。 */
    override fun onClick() {
        super.onClick()
        val current = RuleSettingsState.storeFlow.value
        if (!current.enableAutomator) {
            val required = rulePermissionMode(current.useAutomation).required
            val grants = CapabilityState.snapshot(required)
            val missing = required.firstOrNull { !grants[it] }
            if (missing != null) {
                RuleToast.show(getString(RuleImplRes.string.impl_rule_tile_permission_missing, getString(missing.nameResId)))
                updateTile(RuleRuntimeStatus(enabled = false, missingCapability = missing))
                return
            }
        }
        RuleSettingsState.updateEnableAutomator(!current.enableAutomator)
    }

    /** 折叠快捷设置时释放状态订阅。 */
    override fun onStopListening() {
        listeningJob?.cancel()
        listeningJob = null
        super.onStopListening()
    }

    /** 销毁磁贴宿主时取消协程。 */
    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    /**
     * 展示实际通道状态，旧版系统使用主标签承载缺权提示。
     * @param status 规则运行时快照
     */
    private fun updateTile(status: RuleRuntimeStatus) {
        val tile = qsTile ?: return
        val label = getString(RuleImplRes.string.impl_rule_tile_label)
        val detail = when {
            status.blockedWhileEnabled -> getString(RuleImplRes.string.impl_rule_tile_blocked)
            status.missingCapability != null ->
                getString(RuleImplRes.string.impl_rule_tile_requires, getString(status.missingCapability.nameResId))
            else -> null
        }
        tile.state = if (status.tileActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        // 紧凑磁贴可能隐藏副标题，读屏时仍需说明通道状态。
        tile.contentDescription = if (detail == null) label else "$label · $detail"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = label
            tile.subtitle = detail
        } else {
            tile.label = tile.contentDescription
        }
        tile.updateTile()
    }
}

/** 磁贴反映所选通道的启用状态，规则数量与匹配暂停不改变通道开关。 */
internal val RuleRuntimeStatus.tileActive: Boolean
    get() = enabled && !blockedWhileEnabled && missingCapability == null
