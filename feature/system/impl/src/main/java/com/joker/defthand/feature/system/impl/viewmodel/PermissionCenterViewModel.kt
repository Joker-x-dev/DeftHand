package com.joker.defthand.feature.system.impl.viewmodel

import com.joker.defthand.core.permission.PermissionGate
import android.content.Context
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.system.api.navigation.SystemNavigator
import com.joker.defthand.feature.system.impl.R
import com.joker.defthand.feature.system.impl.data.PermissionSettingsEntry
import com.joker.defthand.feature.system.impl.model.PermissionCenterSnapshot
import com.joker.defthand.feature.system.impl.model.PermissionHealthItem
import com.joker.defthand.feature.system.impl.model.PermissionSettingsTarget
import com.joker.defthand.feature.system.impl.repository.PermissionCenterRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** 页面停止订阅后保留权限检测结果的时长。 */
private const val SUBSCRIPTION_TIMEOUT_MILLIS = 5_000L

/**
 * 权限中心页面 ViewModel
 *
 * 聚合执行通道状态与各权限项的检测结果：无障碍与高级权限来自全局执行通道，
 * 其余权限由 [PermissionCenterRepository] 定时检测；权限项点击后的系统设置跳转也在此发起。
 *
 * @param context 应用上下文，用于拉起系统设置页
 * @param permissionCenterRepository 权限检测仓库
 * @author Joker.X
 */
@HiltViewModel
internal class PermissionCenterViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val permissionCenterRepository: PermissionCenterRepository,
) : BaseViewModel() {
    /** 本次权限中心导航对应的原始授权请求。 */
    private val onCenterReturn = PermissionGate.takeCenterReturn()

    /** 离开权限中心后仅复检本次导航携带的授权请求。 */
    override fun onCleared() {
        super.onCleared()
        onCenterReturn?.invoke()
    }


    /** 全局执行通道状态。 */
    val uiState: StateFlow<PrivilegeUiState> = PrivilegeState.uiState

    /** 首次检测结果，作为状态流首帧值，避免进入页面时权限项短暂缺失。 */
    private val initialSnapshot: PermissionCenterSnapshot = permissionCenterRepository.snapshot()

    /** 页面可见期间定时刷新的权限检测结果。 */
    private val snapshot: StateFlow<PermissionCenterSnapshot> = permissionCenterRepository.observe()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
            initialValue = initialSnapshot,
        )

    /** 应用列表读取是否已授权。 */
    val appListGranted: StateFlow<Boolean> = snapshot
        .map { it.appListGranted }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
            initialValue = initialSnapshot.appListGranted,
        )

    /** 悬浮窗是否已授权。 */
    val overlayGranted: StateFlow<Boolean> = snapshot
        .map { it.overlayGranted }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
            initialValue = initialSnapshot.overlayGranted,
        )

    /** 通知是否已开启。 */
    val notifyGranted: StateFlow<Boolean> = snapshot
        .map { it.notifyGranted }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
            initialValue = initialSnapshot.notifyGranted,
        )

    /** 补充八项权限的就绪状态。 */
    val healthItems: StateFlow<List<PermissionHealthItem>> = snapshot
        .map { it.healthItems() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
            initialValue = initialSnapshot.healthItems(),
        )

    init {
        // 进入页面时刷新 Shizuku 与「写入安全设置」权限，保证授权结果即时可见。
        PrivilegeState.refreshShizuku()
        PrivilegeState.refreshAccessibilityPermission()
    }

    /** 打开开启高级权限页面。 */
    fun onOpenPrivilege() {
        SystemNavigator.toPrivilegeService()
    }

    /**
     * 打开权限项对应的系统设置页。
     *
     * 系统设置页无法拉起时提示用户手动授权，避免点击后没有任何反馈。
     *
     * @param target 目标系统设置页
     * @author Joker.X
     */
    fun onOpenSettings(target: PermissionSettingsTarget) {
        if (!PermissionSettingsEntry.open(context, target)) {
            AppSnackbar.show(R.string.impl_permission_health_settings_unavailable)
        }
    }
}
