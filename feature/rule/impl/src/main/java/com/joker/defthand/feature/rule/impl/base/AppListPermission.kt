package com.joker.defthand.feature.rule.impl.base

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.permission.RuntimePermission

/**
 * 应用列表权限副作用。
 *
 * 部分 ROM（如小米 HyperOS）在没有「应用列表」权限时只会返回极少量应用，导致依赖应用列表的
 * 规则页面整体为空。规则模块所有应用列表页都调用本副作用：检测到被限制时申请一次权限，
 * 授权成功后重新枚举应用。
 *
 * @author Joker.X
 */
@Composable
fun AppListPermissionEffect() {
    val context = LocalContext.current
    // 应用列表是否被 ROM 或权限限制。
    val restricted by AppInfoRepository.appListRestrictedFlow.collectAsState()
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(restricted) {
        if (restricted && !requested) {
            requested = true
            RuntimePermission.requestInstalledApps(context) { granted ->
                if (granted) AppInfoRepository.requestRefresh()
            }
        }
    }
}
