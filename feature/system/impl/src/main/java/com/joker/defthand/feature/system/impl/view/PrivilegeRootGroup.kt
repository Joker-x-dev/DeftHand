package com.joker.defthand.feature.system.impl.view

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.feature.system.api.R as SystemRes
import com.joker.defthand.feature.system.impl.R as ImplRes
import com.joker.defthand.feature.system.impl.component.PermissionListRow

/**
 * Root 启动操作与授权风险说明。
 * @param service 特权服务与设备检测状态
 * @param onStart 请求通过 Root 启动
 */
@Composable
internal fun PrivilegeRootGroup(service: PrivilegeUiState, onStart: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        AppListGroup {
            item(key = "start") {
                val busy = service.rootProbing || service.starting
                val title = stringResource(SystemRes.string.privilege_action_start_root)
                val action = stringResource(ImplRes.string.privilege_enable)
                if (busy || service.rootAvailable) {
                    AppStatusSwitchingPreference(
                        title = title,
                        summary = rootStatusText(service),
                        status = action,
                        switching = busy,
                        onClick = if (busy) null else onStart,
                    )
                } else {
                    PermissionListRow(
                        title = title,
                        summary = rootStatusText(service),
                        value = action,
                        enabled = false,
                    )
                }
            }
            item(key = "warning") {
                AppBasicComponent(
                    title = stringResource(SystemRes.string.privilege_root_warning_title),
                    summary = stringResource(ImplRes.string.privilege_root_caution),
                )
            }
        }
    }
}

/**
 * 取 Root 状态文案。
 *
 * @param uiState 页面状态
 * @return 检测期间由分组操作展示进度，无需重复摘要
 * @author Joker.X
 */
@Composable
private fun rootStatusText(uiState: PrivilegeUiState): String? = when {
    uiState.rootProbing -> null
    uiState.starting -> stringResource(ImplRes.string.privilege_starting)
    uiState.rootAvailable -> stringResource(SystemRes.string.privilege_root_detected)
    else -> stringResource(SystemRes.string.privilege_root_not_detected)
}
