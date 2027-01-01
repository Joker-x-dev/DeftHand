package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.Capability
import android.content.Context
import android.content.pm.PackageManager
import com.joker.defthand.core.accessibility.A11yPresence
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 聊天、工具列表与定时任务共享的执行能力状态。
 *
 * 汇总 Root、无障碍与各项系统授权的当前结果，供工具列表页判断「当前设备」可用范围并展示能力提示。
 * Root 与无障碍订阅全局状态，系统授权没有变化通知，因此在页面回到前台或切换标签时主动刷新。
 *
 * 检测只读取授权结果，不主动申请授权；权限中心负责授权流程，本状态只把缺失能力映射到对应入口。
 *
 * @param context 应用上下文
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AgentToolCapabilityState @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : AgentCapabilitySource {

    /** 手动刷新信号，用于重新检测没有系统变化通知的授权。 */
    private val refreshSignal = MutableStateFlow(0)

    /** 设备能力快照可变状态源。 */
    private val _capabilities = MutableStateFlow(snapshot())

    /** 对外暴露的设备能力快照。 */
    val capabilities: StateFlow<AgentToolCapabilities> = _capabilities.asStateFlow()

    init {
        // Root 与无障碍由全局状态驱动；系统授权只能按刷新信号重新检测。
        applicationScope.launch {
            combine(
                PrivilegeState.uiState,
                A11yPresence.running,
                refreshSignal,
            ) { _, _, _ -> snapshot() }.collect { snapshot -> _capabilities.value = snapshot }
        }
    }

    /** 重新检测系统授权。 */
    fun refresh() {
        refreshSignal.update { value -> value + 1 }
    }

    /**
     * 读取当前设备能力快照。
     *
     * @return 设备能力快照
     * @author Joker.X
     */
    override fun snapshot(): AgentToolCapabilities {
        val privilege = PrivilegeState.uiState.value
        return AgentToolCapabilities(
            rootAvailable = privilege.rootExecution,
            shellAvailable = privilege.shellExecution,
            accessibilityAvailable = A11yPresence.running.value,
            notificationsAllowed = CapabilityState.systemGranted(context, Capability.LISTENER),
            usageAllowed = CapabilityState.systemGranted(context, Capability.USAGE),
            locationAllowed = CapabilityState.systemGranted(context, Capability.LOCATION),
            calendarReadable = CapabilityState.systemGranted(context, Capability.CALENDAR_READ),
            calendarWritable = CapabilityState.systemGranted(context, Capability.CALENDAR_WRITE),
            flashlightAvailable = hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH),
            hotspotAvailable = true,
            nfcAvailable = hasSystemFeature(PackageManager.FEATURE_NFC),
            nightLightAvailable = true,
        )
    }

    /**
     * 查询设备是否具备指定系统特性。
     *
     * @param feature 系统特性名
     * @return 具备时为 true
     * @author Joker.X
     */
    private fun hasSystemFeature(feature: String): Boolean =
        context.packageManager.hasSystemFeature(feature)

}

/** 每次工具调用前读取实际授权的入口。 */
internal fun interface AgentCapabilitySource {
    /**
     * 查询当前设备与执行服务。
     * @return 最新能力快照
     */
    fun snapshot(): AgentToolCapabilities
}
