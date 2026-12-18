package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.core.content.ContextCompat

/**
 * 本地 MCP 服务局域网访问所需的本地网络权限状态。
 *
 * Android 17 起访问局域网需要本地网络运行时权限；更低版本无需该权限，按已授权处理。
 *
 * @author Joker.X
 */
internal object McpLocalNetworkPermission {

    /** 引入本地网络运行时权限的系统版本。 */
    private const val LOCAL_NETWORK_PERMISSION_API = 37

    /**
     * 当前系统版本是否需要申请本地网络权限。
     *
     * @return 需要申请时为 true
     */
    @ChecksSdkIntAtLeast(api = LOCAL_NETWORK_PERMISSION_API)
    fun isRequired(): Boolean = Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_API

    /**
     * 判断本地网络权限是否已具备。
     *
     * @param context 应用上下文
     * @return 无需该权限或已授予时为 true
     */
    fun isGranted(context: Context): Boolean {
        if (!isRequired()) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) ==
            PackageManager.PERMISSION_GRANTED
    }
}
