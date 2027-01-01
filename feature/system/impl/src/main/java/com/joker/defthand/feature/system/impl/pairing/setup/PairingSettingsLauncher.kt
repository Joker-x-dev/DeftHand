package com.joker.defthand.feature.system.impl.pairing.setup

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.system.impl.pairing.notification.WirelessPairingNotifier

/**
 * 配对流程相关的系统设置页启动入口。
 *
 * 统一校验系统设置包名并处理启动失败，避免页面层重复拼装设置意图。
 *
 * @author Joker.X
 */
internal object PairingSettingsLauncher {

    /**
     * 打开系统开发者选项或无线调试页面。
     *
     * @param context 上下文
     * @return 启动成功时为 true
     * @author Joker.X
     */
    fun openDeveloperSettings(context: Context): Boolean {
        val fallback = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        return openTrustedPage(context, DeveloperSettings.wirelessDebuggingPage() + fallback)
    }

    /**
     * 按优先级尝试系统设置入口，跳过未导出、缺少调用权限或启动失败的页面。
     * @param context 启动上下文
     * @param intents 由配对流程构造的候选入口
     * @return 是否成功启动可信系统设置页
     */
    fun openTrustedPage(context: Context, intents: List<Intent>): Boolean {
        for (candidate in intents) {
            val trusted = DeveloperOptionsNavigator.trustedSettingsIntent(context, candidate) ?: continue
            if (launch(context, trusted, "打开系统设置入口失败")) return true
        }
        return false
    }

    /**
     * 打开应用通知设置页。
     *
     * @param context 上下文
     * @return 启动成功时为 true
     * @author Joker.X
     */
    fun openNotificationSettings(context: Context): Boolean =
        launch(context, WirelessPairingNotifier.notificationSettingsIntent(context), "打开通知设置失败")

    /**
     * 启动系统设置页面。
     *
     * @param context 上下文
     * @param intent 目标设置页意图
     * @param errorMessage 启动失败日志
     * @return 启动成功时为 true
     * @author Joker.X
     */
    private fun launch(context: Context, intent: Intent, errorMessage: String): Boolean =
        runCatching {
            context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { AppLogger.d(errorMessage, it) }.isSuccess
}
