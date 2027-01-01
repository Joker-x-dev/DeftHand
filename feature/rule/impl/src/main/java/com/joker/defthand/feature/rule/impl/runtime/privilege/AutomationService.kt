package com.joker.defthand.feature.rule.impl.runtime.privilege

import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.core.automation.privilege.toPrivilegeSource
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.Capability
import android.annotation.SuppressLint
import android.app.UiAutomation
import android.app.UiAutomationHidden
import android.graphics.Bitmap
import android.os.HandlerThread
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.joker.defthand.core.automation.privilege.PrivilegeContext
import com.joker.defthand.core.automation.privilege.ProxyUiAutomationConnection
import com.joker.defthand.core.automation.privilege.UiAutomationPresence
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.automation.privilege.toHidden
import com.joker.defthand.core.automation.privilege.toPublic
import com.joker.defthand.feature.rule.impl.runtime.engine.A11yCommonImpl
import com.joker.defthand.feature.rule.impl.runtime.engine.A11yRuleEngine
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.feature.rule.impl.runtime.engine.AutomationChannelState
import com.joker.defthand.core.accessibility.A11yChannel
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.core.foundation.util.AndroidTargetCompat
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * 自动化执行通道。
 *
 * 通过特权服务注册 UiAutomation 读取页面节点，不占用系统无障碍开关，
 * 因此不会出现无障碍提示，也不会被应用检测为使用无障碍。
 *
 * @author Joker.X
 */
class AutomationService private constructor(
    private val privilegeContext: PrivilegeContext,
) : A11yCommonImpl {

    override val mode = A11yChannel.AutomationMode

    private val handlerThread = HandlerThread("UiAutomatorHandlerThread")

    private val proxyConnection = ProxyUiAutomationConnection(
        serverInfo = privilegeContext.serverInfo,
        onRegister = { owner, client, userId, flags ->
            privilegeContext.registerUiTestAutomationService(
                owner = owner,
                client = client,
                info = createUiAutomationServiceInfo(),
                userId = userId,
                flags = flags,
            )
        },
        onUnregister = { client -> privilegeContext.unregisterUiTestAutomationService(client) },
        isRotationFrozen = { privilegeContext.isRotationFrozen() },
        getDefaultDisplayRotation = { privilegeContext.getDefaultDisplayRotation() },
        freezeRotation = { rotation, caller -> privilegeContext.freezeRotation(rotation, caller) },
        thawRotation = { caller -> privilegeContext.thawRotation(caller) },
    )

    private val uiAutomationDelegate = lazy {
        UiAutomationHidden(handlerThread.looper, proxyConnection).toPublic
    }
    private val uiAutomation by uiAutomationDelegate

    override val scope = MainScope()

    override val ruleEngine by lazy { A11yRuleEngine(this) }

    private val listener = UiAutomation.OnAccessibilityEventListener { event ->
        ruleEngine.onA11yEvent(event)
    }

    /**
     * 通过 UiAutomation 截取当前屏幕。
     *
     * 自动化通道截图不受无障碍截图的目标窗口限制，可截取整屏；失败或版本不支持时返回 null。
     *
     * @return 当前屏幕截图
     * @author Joker.X
     */
    override suspend fun screenshot(): Bitmap? = withContext(Dispatchers.Default) {
        if (!connected) return@withContext null
        runCatching { uiAutomation.takeScreenshot() }
            .onFailure { AppLogger.d("自动化截图失败", it) }
            .getOrNull()
    }

    override val windowNodeInfo: AccessibilityNodeInfo?
        get() = uiAutomation.rootInActiveWindow

    override val windowInfos: List<AccessibilityWindowInfo>
        get() = uiAutomation.windows

    private val startTime = System.currentTimeMillis()

    override var justStarted: Boolean = true
        get() {
            if (field) {
                field = System.currentTimeMillis() - startTime < 3_000
            }
            return field
        }

    private var connected = false

    /**
     * 连接 UiAutomation。
     *
     * 使用 `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES` 避免连通时压制其他无障碍服务。
     *
     * @author Joker.X
     */
    private fun connect() {
        handlerThread.start()
        uiAutomation.toHidden.connect(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        uiAutomation.setOnAccessibilityEventListener(listener)
        connected = true
        RuleToast.show("自动化已启动")
    }

    /**
     * 断开 UiAutomation。
     *
     * @author Joker.X
     */
    private fun disconnect() {
        scope.cancel()
        handlerThread.quit()
        if (!uiAutomationDelegate.isInitialized()) return
        val wasConnected = connected
        try {
            if (wasConnected) {
                uiAutomation.setOnAccessibilityEventListener(null)
            }
            uiAutomation.toHidden.disconnect()
        } catch (e: Exception) {
            AppLogger.d("断开自动化失败", e)
        } finally {
            uiAutomation.quitRemoteCallbackThread()
            connected = false
            if (wasConnected) {
                RuleToast.show(if (tempShutdownFlag) "自动化局部关闭" else "自动化已关闭")
            }
        }
    }

    private var tempShutdownFlag = false
    private val shutdownFlag = atomic(false)

    override fun shutdown(temp: Boolean) {
        if (!shutdownFlag.compareAndSet(expect = false, update = true)) return
        if (temp) {
            tempShutdownFlag = true
        }
        try {
            disconnect()
        } finally {
            if (AutomationChannelState.flow.compareAndSet(this, null)) {
                A11yRuntime.updateAutomationChannel(null)
            }
            UiAutomationPresence.update(false)
        }
    }

    companion object {
        private val connectLock = Any()

        /** 仅在规则服务启用且选择特权通道时建立规则专用自动化会话。 */
        private fun isRuleAutomationEnabled(): Boolean =
            RuleSettingsState.storeFlow.value.let { it.enableAutomator && it.useAutomation } &&
                CapabilityState.isGranted(Capability.APP_LIST) &&
                privilegeContextFlow.value.toPrivilegeSource().let { it == PrivilegeSource.SHELL || it == PrivilegeSource.ROOT }

        /**
         * 判断 UiAutomation 是否被其他应用占用。
         *
         * @return 被占用时返回 true
         * @author Joker.X
         */
        fun isOtherUiAutomationRunning(): Boolean {
            if (AutomationChannelState.flow.value != null) return false
            return privilegeContextFlow.value?.isUiAutomationRunning() ?: false
        }

        /**
         * 提示自动化服务被占用。
         *
         * @author Joker.X
         */
        fun showOccupiedWarning() {
            RuleToast.show("自动化服务被其他应用占用")
        }

        /**
         * 尝试连接自动化通道。
         *
         * @author Joker.X
         */
        fun tryConnect() {
            synchronized(connectLock) {
                if (!isRuleAutomationEnabled()) return
                if (AutomationChannelState.flow.value != null) return
                val context = privilegeContextFlow.value ?: return
                try {
                    if (isOtherUiAutomationRunning()) {
                        showOccupiedWarning()
                        return
                    }
                } catch (e: Exception) {
                    AppLogger.d("检测自动化状态失败", e)
                    return
                }
                val instance = AutomationService(context)
                try {
                    instance.connect()
                    if (AutomationChannelState.flow.value != null) {
                        instance.shutdown(true)
                        return
                    }
                    AutomationChannelState.update(instance)
                    A11yRuntime.onChannelConnected(instance)
                    if (
                        !isRuleAutomationEnabled() || privilegeContextFlow.value !== context ||
                        !context.serverLifecycleBinder.pingBinder()
                    ) {
                        instance.shutdown(true)
                        return
                    }
                    UiAutomationPresence.update(true)
                } catch (e: Exception) {
                    instance.shutdown(true)
                    RuleToast.show("自动化启动失败：${e.message}")
                    AppLogger.d("自动化启动失败", e)
                }
            }
        }
    }
}

/** UiAutomation 回调线程字段，连接失败时用于兜底关闭。 */
private val remoteCallbackThreadField by lazy {
    if (AndroidTargetCompat.P) {
        @SuppressLint("SoonBlockedPrivateApi")
        UiAutomation::class.java.getDeclaredField("mRemoteCallbackThread").apply {
            isAccessible = true
        }
    } else {
        null
    }
}

/**
 * 关闭 UiAutomation 的回调线程。
 *
 * 连接阶段同步失败时 `disconnect()` 可能来不及关闭该线程。
 *
 * @author Joker.X
 */
private fun UiAutomation.quitRemoteCallbackThread() {
    try {
        remoteCallbackThreadField?.let { field ->
            (field.get(this) as? HandlerThread)?.quit()
            field.set(this, null)
        }
    } catch (e: Exception) {
        AppLogger.d("关闭 UiAutomation 回调线程失败", e)
    }
}
