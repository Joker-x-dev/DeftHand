package com.joker.defthand.feature.rule.impl.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 规则服务快捷开关磁贴。
 *
 * 通知栏磁贴只切换「规则服务开关」这一用户意图，与首页悬浮按钮共用同一份状态；
 * 共享无障碍服务保持连接时，磁贴仍按规则总开关显示激活态。
 *
 * @author Joker.X
 */
class RuleTileService : TileService() {

    private val serviceScope = MainScope()

    private var listeningJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        // 每次展开通知栏都同步规则总开关。
        listeningJob?.cancel()
        listeningJob = serviceScope.launch {
            RuleSettingsState.storeFlow
                .map { it.enableAutomator }
                .distinctUntilChanged()
                .collect { running -> updateTile(running) }
        }
    }

    override fun onClick() {
        super.onClick()
        RuleSettingsState.toggleEnableAutomator()
    }

    override fun onStopListening() {
        listeningJob?.cancel()
        listeningJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    /**
     * 更新磁贴激活态。
     *
     * @param running 规则总开关是否开启
     * @author Joker.X
     */
    private fun updateTile(running: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
