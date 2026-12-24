package com.joker.defthand.feature.system.impl.pairing.setup

import android.content.Context
import android.content.Intent
import com.joker.defthand.core.accessibility.A11yChannelHost
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.system.impl.pairing.PairingAppLauncher
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingCoordinator
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingStatus
import com.joker.defthand.feature.system.impl.pairing.effectiveStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 无线调试一键协助引导。
 *
 * 在无障碍可用时依次打开并操作开发者选项、USB 调试、无线调试与配对弹窗，
 * 用户只需确认系统弹窗，配对码由通知输入或自动读取完成。
 *
 * @author Joker.X
 */
internal object AssistedDeveloperSetup {

    /** 协助流程结果。 */
    enum class AssistOutcome {

        /** 已完成自动引导，配对窗口已打开。 */
        Done,

        /** 无障碍不可用，流程停止。 */
        Stopped,

        /** 自动引导失败，交回用户手动操作。 */
        Failed,

        /** 设备缺少无线调试能力，需要连接电脑。 */
        NeedsComputer,
    }

    /**
     * 执行一键协助引导。
     *
     * @param context 上下文
     * @param profile 机型引导配置
     * @param onConfirmation 系统弹窗展示状态回调
     * @return 协助流程结果
     * @author Joker.X
     */
    suspend fun run(
        context: Context,
        profile: DeveloperOptionsProfile? = null,
        onConfirmation: (Boolean) -> Unit = {},
    ): AssistOutcome = withContext(Dispatchers.Main.immediate) {
        try {
            val service = ensureService() ?: return@withContext AssistOutcome.Stopped
            if (!canContinue(context, service)) return@withContext AssistOutcome.Stopped
            val resolvedProfile = profile ?: DeveloperOptionsProfiles.forDevice()
                ?: return@withContext finish(AssistOutcome.Failed)

            if (!DeveloperSettings.developerOptions(context.contentResolver)) {
                val entry = when (resolvedProfile.start) {
                    DeveloperOptionsStart.AboutPhone -> DeveloperSettings.aboutPhone().take(1)
                    DeveloperOptionsStart.DeveloperOptions -> DeveloperSettings.developerOptionsPage().take(1)
                }
                if (!openPage(context, entry)) {
                    return@withContext finish(AssistOutcome.Failed)
                }
                val enabled = DeveloperOptionsNavigator.enable(context, resolvedProfile, onConfirmation)
                if (!enabled) return@withContext finish(AssistOutcome.Failed)
            }

            if (needsPairing()) {
                if (!DeveloperSettings.usbDebugging(context.contentResolver)) {
                    if (!openPage(context, DeveloperSettings.usbDebuggingPage())) {
                        return@withContext finish(AssistOutcome.Failed)
                    }
                    val enabled = DeveloperOptionsNavigator.enableUsbDebugging(context, onConfirmation)
                    if (!enabled) return@withContext finish(AssistOutcome.Failed)
                }
                if (DeveloperSettings.wirelessDebuggingMissing(context.contentResolver)) {
                    return@withContext finish(AssistOutcome.NeedsComputer)
                }
                // 无线调试已开启时仍需打开无线调试页，后续导航只识别该页面上的配对入口
                if (!openPage(context, DeveloperSettings.wirelessDebuggingPage())) {
                    return@withContext finish(AssistOutcome.Failed)
                }
                WirelessPairingCoordinator.begin()
                val opened = WirelessPairingNavigator.openPairing(
                    context = context,
                    layout = resolvedProfile.wirelessLayout,
                    onConfirmation = onConfirmation,
                )
                if (!opened) return@withContext finish(AssistOutcome.Failed)
            }
            AssistOutcome.Done
        } finally {
            // 配对会话未启动时释放辅助通道，避免辅助通道长期占用并持续订阅事件
            if (!WirelessPairingCoordinator.active.value) {
                A11yRuntime.setAssistActive(false)
            }
        }
    }

    /**
     * 确保辅助通道已绑定。
     *
     * 系统无障碍服务未启用规则时不会主动绑定通道，需要先激活辅助通道并等待绑定完成，
     * 超时仍未绑定时关闭辅助标记并返回 null。
     *
     * @return 可用无障碍通道，无法绑定时为 null
     * @author Joker.X
     */
    private suspend fun ensureService(): A11yChannelHost? {
        A11yRuntime.service?.let { return it }
        A11yRuntime.setAssistActive(true)
        val service = A11yRuntime.awaitService(1_000L)
        if (service == null) A11yRuntime.setAssistActive(false)
        return service
    }

    /**
     * 判断当前是否仍可继续自动引导。
     *
     * @param context 上下文
     * @param service 发起引导时的无障碍通道实例
     * @return 无障碍通道未变化时返回 true
     * @author Joker.X
     */
    private fun canContinue(context: Context, service: Any): Boolean {
        if (A11yRuntime.service !== service) return false
        val foreground = DeveloperOptionsNavigator.hasForegroundSettings()
        return foreground || context.packageName == AppRuntimeContext.application.packageName
    }

    /**
     * 判断当前状态是否需要重新配对。
     *
     * @return 未配对或失败需要修复时返回 true
     * @author Joker.X
     */
    private fun needsPairing(): Boolean {
        val status = WirelessPairingCoordinator.status.value
        val effective = effectiveStatus(status, WirelessPairingCoordinator.repairing.value)
        return effective is WirelessPairingStatus.NotPaired ||
            status is WirelessPairingStatus.Failed &&
            (status.duringPairing || status.repairable)
    }

    /**
     * 打开系统设置页。
     *
     * @param context 上下文
     * @param intents 按优先级排列的设置页意图
     * @return 打开成功时为 true
     * @author Joker.X
     */
    private suspend fun openPage(context: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            val trusted = DeveloperOptionsNavigator.trustedSettingsIntent(context, intent) ?: continue
            val launched = runCatching {
                context.startActivity(Intent(trusted).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (launched) {
                delay(500L)
                return true
            }
        }
        return false
    }

    /**
     * 处理失败结果，系统设置位于前台时回到应用展示提示。
     *
     * @param outcome 协助结果
     * @return 原协助结果
     * @author Joker.X
     */
    private fun finish(outcome: AssistOutcome): AssistOutcome {
        if (outcome == AssistOutcome.Failed || outcome == AssistOutcome.NeedsComputer) {
            if (DeveloperOptionsNavigator.hasForegroundSettings()) {
                if (!PairingAppLauncher.openApp(AppRuntimeContext.application)) {
                    AppLogger.d("返回应用失败")
                }
            }
        }
        return outcome
    }
}
