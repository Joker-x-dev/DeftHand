package com.joker.defthand.feature.rule.impl.runtime.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.impl.RuleSnapshotCapture
import com.joker.defthand.feature.rule.api.selector.MatchOptions
import com.joker.defthand.feature.rule.api.selector.NodeAdapter
import com.joker.defthand.feature.rule.api.selector.Selector
import com.joker.defthand.feature.rule.api.selector.SelectorCompileResult
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.rule.api.model.runtimeOptions
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.feature.rule.api.model.lastTriggerTime
import com.joker.defthand.feature.rule.api.model.appChangeTime

/**
 * 无障碍附加能力。
 *
 * 维护屏幕亮灭状态、按音量变化与特征事件触发快照采集；屏幕状态是无障碍事件过滤的前提，
 * 屏幕关闭后系统仍会投递部分事件。
 *
 * @author Joker.X
 */

/** 当前屏幕是否处于交互状态。 */
@Volatile
var isScreenInteractive = true
    private set

/**
 * 处理引擎关注的附加事件。
 *
 * @param event 无障碍事件
 * @author Joker.X
 */
fun onA11yFeatEvent(event: AccessibilityEvent) {
    if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
        watchCaptureScreenshot(event)
    }
}

private val screenStateReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        isScreenInteractive = when (action) {
            Intent.ACTION_SCREEN_ON -> true
            Intent.ACTION_SCREEN_OFF -> false
            Intent.ACTION_USER_PRESENT -> true
            else -> isScreenInteractive
        }
        if (isScreenInteractive && RuleSettingsState.storeFlow.value.enableAutomator) {
            val now = System.currentTimeMillis()
            if (now - appChangeTime > 500) {
                A11yRuntime.onScreenForcedActive()
            }
        }
    }
}

/** 特征事件选择器缓存，避免每个事件都重新编译。 */
private var tempEventSelector = "" to (null as Selector?)

/** 读取事件可匹配的属性。 */
private fun AccessibilityEvent.getEventAttr(name: String): Any? = when (name) {
    "name" -> className
    "desc" -> contentDescription
    "text" -> text
    else -> null
}

/**
 * 无障碍事件节点适配器。
 *
 * 特征事件选择器以单个事件为匹配根，事件本身没有子节点与父节点。
 *
 * @author Joker.X
 */
private object A11yEventNodeAdapter : NodeAdapter<AccessibilityEvent>() {
    override fun getAttr(target: Any, name: String): Any? = when (target) {
        is AccessibilityEvent -> target.getEventAttr(name)
        is List<*> -> when (name) {
            "size" -> target.size
            else -> null
        }

        else -> null
    }

    override fun getInvoke(target: Any, name: String, args: List<Any>): Any? = when (target) {
        is List<*> -> when (name) {
            "get" -> (args.singleOrNull() as? Int)?.let(target::getOrNull)
            else -> null
        }

        else -> null
    }

    override fun getName(node: AccessibilityEvent): String? = node.className?.toString()

    override fun getChildCount(node: AccessibilityEvent): Int = 0

    override fun getChild(node: AccessibilityEvent, index: Int): AccessibilityEvent? = null

    override fun getParent(node: AccessibilityEvent): AccessibilityEvent? = null

    override fun getNodeKey(node: AccessibilityEvent): Any = node
}

/**
 * 按特征事件选择器触发快照采集。
 *
 * @param event 无障碍事件
 * @author Joker.X
 */
private fun watchCaptureScreenshot(event: AccessibilityEvent) {
    val settings = RuleSettingsState.storeFlow.value
    if (!settings.runtimeOptions.captureScreenshot) return
    if (settings.screenshotTargetAppId.isEmpty()) return
    if (event.packageName?.toString() != settings.screenshotTargetAppId) return
    if (tempEventSelector.first != settings.screenshotEventSelector) {
        val result = Selector.compile(settings.screenshotEventSelector)
        tempEventSelector = settings.screenshotEventSelector to
            (result as? SelectorCompileResult.Success)?.value
    }
    val selector = tempEventSelector.second ?: return
    if (selector.match(event, A11yEventNodeAdapter, MatchOptions(fastQuery = false)) == null) return
    triggerSnapshot()
}

/** 系统音量变化广播，系统未公开该常量。 */
private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"

/** 音量快照的触发间隔，避免连续按键时重复采集。 */
private const val VOLUME_TRIGGER_INTERVAL = 3000L

/**
 * 创建音量变化接收器。
 *
 * @return 广播接收器
 * @author Joker.X
 */
private fun createVolumeReceiver() = object : BroadcastReceiver() {
    private var lastTriggerTime = -1L

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != VOLUME_CHANGED_ACTION || !RuleSettingsState.storeFlow.value.runtimeOptions.captureVolumeChange) return
        val now = System.currentTimeMillis()
        if (now - lastTriggerTime > VOLUME_TRIGGER_INTERVAL && !ScreenMetrics.isScreenLock()) {
            lastTriggerTime = now
            triggerSnapshot()
        }
    }
}

/**
 * 按开关注册或注销音量快照监听。
 *
 * @author Joker.X
 */
private fun initCaptureVolume() {
    var receiver: BroadcastReceiver? = null
    val changeRegister: (Boolean) -> Unit = { enabled ->
        receiver?.let {
            runCatching { AppRuntimeContext.application.unregisterReceiver(it) }
        }
        receiver = if (enabled) {
            createVolumeReceiver().apply {
                ContextCompat.registerReceiver(
                    AppRuntimeContext.application,
                    this,
                    IntentFilter(VOLUME_CHANGED_ACTION),
                    ContextCompat.RECEIVER_EXPORTED,
                )
            }
        } else {
            null
        }
    }
    appScope.launch(Dispatchers.IO) {
        RuleSettingsState.storeFlow
            .map { it.runtimeOptions.captureVolumeChange }
            .distinctUntilChanged()
            .collect(changeRegister)
    }
}

/**
 * 触发一次快照采集。
 *
 * @author Joker.X
 */
private fun triggerSnapshot() {
    val capture = RuleSnapshotCapture.capture ?: return
    appScope.launch {
        if (!RuleSettingsState.storeFlow.value.enableAutomator) return@launch
        runCatching { capture() }.onFailure { AppLogger.d("快照采集失败", it) }
    }
}

/**
 * 注册屏幕状态与音量快照监听。
 *
 * @author Joker.X
 */
fun initA11yFeat() {
    val application = AppRuntimeContext.application
    appScope.launch {
        var screenReceiverRegistered = false
        RuleSettingsState.storeFlow.map { it.enableAutomator }.distinctUntilChanged().collect { enabled ->
            if (enabled) {
                isScreenInteractive = (application.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
                ContextCompat.registerReceiver(
                    application,
                    screenStateReceiver,
                    IntentFilter().apply {
                        addAction(Intent.ACTION_SCREEN_ON)
                        addAction(Intent.ACTION_SCREEN_OFF)
                        addAction(Intent.ACTION_USER_PRESENT)
                    },
                    ContextCompat.RECEIVER_EXPORTED,
                )
            } else if (screenReceiverRegistered) {
                application.unregisterReceiver(screenStateReceiver)
            }
            screenReceiverRegistered = enabled
        }
    }
    initCaptureVolume()
}
