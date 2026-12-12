package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.geometry.Offset
import com.joker.defthand.core.accessibility.A11yQueryResult
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.accessibility.PackageWindowVisibility
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.impl.runtime.action.ActionExecutor
import com.joker.defthand.feature.ai.impl.runtime.action.AiActionMarker
import com.joker.defthand.feature.ai.impl.runtime.action.AiActionMarkerBus
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import com.joker.defthand.feature.ai.impl.runtime.display.AiRunScreenSession
import com.joker.defthand.feature.ai.impl.runtime.perception.NodeExtractor
import com.joker.defthand.feature.ai.impl.runtime.perception.ScreenElement
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.markdown.child
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 无障碍动作执行接口的生产实现。
 *
 * 将工具执行层的动作语义映射到本轮目标界面：坐标手势与全局动作按目标屏派发，文本写入经节点
 * ACTION_SET_TEXT 并读回校验，剪贴板与屏幕尺寸按目标屏读取。系统查询统一走无障碍查询执行器，
 * 避免在主线程等待系统 Binder。
 *
 * 目标界面由 [AiRunScreenSession] 决定：小窗开启且本轮已执行界面动作时指向虚拟屏，关闭时为主屏。
 * 只有点击、长按、滑动、文本写入、全局动作这类真正的界面动作会申请目标屏并触发建屏；节点采集、
 * 尺寸与窗口可见性读取只读取当前目标，不会因为观察而建立虚拟屏。每次点击、长按、滑动与文本写入
 * 成功后向 [AiActionMarkerBus] 发出落点标记，供悬浮层绘制点击特效。
 *
 * @param executor 统一动作执行接口，负责按屏号注入手势
 * @param screen 本轮屏幕目标会话
 * @author Joker.X
 */
internal class A11yToolActionGateway @Inject constructor(
    private val executor: ActionExecutor,
    private val screen: AiRunScreenSession,
) : AgentToolActionGateway {

    /**
     * 判断无障碍通道是否已连接。
     *
     * @return 通道实例存在时为 true
     * @author Joker.X
     */
    override fun accessibilityConnected(): Boolean = A11yRuntime.service != null

    /**
     * 读取本轮目标屏的像素尺寸。
     *
     * 虚拟屏按小窗会话上报的逻辑尺寸，主屏沿用系统屏幕尺寸。
     *
     * @return 屏幕尺寸，读取失败时为 null
     * @author Joker.X
     */
    override suspend fun screenSize(): AgentToolSize? = withContext(Dispatchers.Default) {
        val target = screen.observe()
        if (target.isVirtual) {
            val width = AiDisplaySession.displayWidth
            val height = AiDisplaySession.displayHeight
            return@withContext if (width > 0 && height > 0) AgentToolSize(width, height) else null
        }
        runCatching {
            val size = ScreenMetrics.getScreenSize()
            if (size.width > 0 && size.height > 0) {
                AgentToolSize(size.width, size.height)
            } else {
                null
            }
        }.getOrNull()
    }

    /**
     * 采集当前界面的节点列表。
     *
     * @return 节点列表；通道不可用时为 null
     * @author Joker.X
     */
    override suspend fun currentNodes(): List<AgentToolNode>? {
        val displayId = screen.observe().displayId
        val result = queryNodes(displayId)
        return when (result) {
            is A11yQueryResult.Completed -> result.value.map { element -> element.toToolNode() }
            is A11yQueryResult.Failed,
            A11yQueryResult.Busy,
            A11yQueryResult.TimedOut,
            A11yQueryResult.Closed,
            -> null
        }
    }

    /**
     * 读取当前界面签名。
     *
     * 签名与观察快照的节点指纹同源，都由节点编号与名称序列构成，用于判断快照是否过期。
     *
     * @return 界面签名；通道不可用时为 null
     * @author Joker.X
     */
    override suspend fun currentSignature(): String? {
        val nodes = currentNodes() ?: return null
        return AgentObservationFreshness.fingerprint(nodes)
    }

    /**
     * 点击坐标。
     *
     * @param point 屏幕像素坐标
     * @return 手势已派发时为 true
     * @author Joker.X
     */
    override suspend fun tap(point: AgentToolPoint): Boolean = withContext(Dispatchers.Default) {
        val displayId = screen.awaitForAction().displayId
        val success = executor.tap(point.x, point.y, displayId)
        if (success) {
            emitMarker(listOf(Offset(point.x, point.y)), KIND_TAP)
        }
        success
    }

    /**
     * 长按坐标。
     *
     * @param point 屏幕像素坐标
     * @param durationMs 按压时长
     * @return 手势已派发时为 true
     * @author Joker.X
     */
    override suspend fun longPress(
        point: AgentToolPoint,
        durationMs: Long,
    ): Boolean = withContext(Dispatchers.Default) {
        val displayId = screen.awaitForAction().displayId
        val success = if (displayId == Display.DEFAULT_DISPLAY) {
            val stroke = GestureDescription.StrokeDescription(
                Path().apply { moveTo(point.x, point.y) },
                0L,
                durationMs.coerceAtLeast(1L),
            )
            A11yRuntime.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build())
        } else {
            executor.longPress(point.x, point.y, displayId)
        }
        if (success) {
            emitMarker(listOf(Offset(point.x, point.y)), KIND_TAP)
        }
        success
    }

    /**
     * 从一个坐标滑动到另一个坐标。
     *
     * @param from 起点
     * @param to 终点
     * @param durationMs 滑动时长
     * @return 手势已派发时为 true
     * @author Joker.X
     */
    override suspend fun swipe(
        from: AgentToolPoint,
        to: AgentToolPoint,
        durationMs: Long,
    ): Boolean = withContext(Dispatchers.Default) {
        val displayId = screen.awaitForAction().displayId
        val success = executor.swipe(from.x, from.y, to.x, to.y, durationMs, displayId)
        if (success) {
            emitMarker(listOf(Offset(from.x, from.y), Offset(to.x, to.y)), KIND_SWIPE)
        }
        success
    }

    /**
     * 向输入框写入文本。
     *
     * 指定目标节点时按快照范围定位当前可编辑节点，未指定时使用持有输入焦点的输入框，
     * 都没有则回退到界面内首个可编辑节点。写入后刷新节点并读回文本，作为写入校验结果。
     * 虚拟屏上没有输入法，节点写入失败时回退到小窗会话的剪贴板粘贴通道。
     *
     * @param text 文本内容
     * @param mode 写入方式
     * @param target 目标输入节点
     * @return 写入结果
     * @author Joker.X
     */
    override suspend fun inputText(
        text: String,
        mode: AgentTextMode,
        target: AgentToolNode?,
    ): AgentTextInputResult = withContext(Dispatchers.Default) {
        val displayId = screen.awaitForAction().displayId
        val root = rootOn(displayId) ?: return@withContext AgentTextInputResult.Unavailable
        val node = (when {
            target != null -> findEditableAt(root, target)
            else -> focusedEditable(root) ?: firstEditable(root)
        }) ?: if (displayId == Display.DEFAULT_DISPLAY) {
            return@withContext AgentTextInputResult.NoTarget
        } else {
            // 虚拟屏节点缺失时改走小窗剪贴板粘贴，避免任务因读不到节点而中断。
            return@withContext if (AiDisplaySession.inputText(text)) {
                AgentTextInputResult.Applied(verified = false).also {
                    target?.let { it2 -> emitMarker(listOf(Offset(it2.centerX, it2.centerY)), KIND_INPUT) }
                }
            } else {
                AgentTextInputResult.Rejected
            }
        }
        val readableExisting = !node.isShowingHintText && !node.isPassword
        val existing = if (readableExisting) node.text?.toString().orEmpty() else ""
        val expected = when (mode) {
            AgentTextMode.REPLACE -> text
            AgentTextMode.APPEND -> existing + text
        }
        if (!node.isFocused) {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        }
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
        }
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) {
            return@withContext AgentTextInputResult.Rejected
        }
        val verified = runCatching {
            node.refresh()
            val actual = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
            actual == expected
        }.getOrDefault(false)
        target?.let { emitMarker(listOf(Offset(it.centerX, it.centerY)), KIND_INPUT) }
        AgentTextInputResult.Applied(verified = verified)
    }

    /**
     * 触发输入法回车。
     *
     * @return 已触发时为 true
     * @author Joker.X
     */
    override suspend fun pressEnter(): Boolean = withContext(Dispatchers.Default) {
        val root = rootOn(screen.awaitForAction().displayId) ?: return@withContext false
        val node = focusedEditable(root) ?: firstEditable(root) ?: return@withContext false
        node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }

    /**
     * 把剪贴板文本粘贴到当前输入框。
     *
     * @return 粘贴结果
     * @author Joker.X
     */
    override suspend fun pasteClipboard(): AgentClipboardPaste = when (val read = readClipboard()) {
        is AgentClipboardRead.Text -> if (read.value.isEmpty()) {
            AgentClipboardPaste.Empty
        } else {
            when (inputText(read.value, AgentTextMode.APPEND, null)) {
                is AgentTextInputResult.Applied -> AgentClipboardPaste.Pasted(read.value.length)
                AgentTextInputResult.NoTarget -> AgentClipboardPaste.NoTarget
                AgentTextInputResult.Rejected,
                AgentTextInputResult.Unavailable,
                -> AgentClipboardPaste.Unavailable
            }
        }

        AgentClipboardRead.Empty -> AgentClipboardPaste.Empty
        AgentClipboardRead.Unavailable -> AgentClipboardPaste.Unavailable
    }

    /**
     * 执行系统全局动作。
     *
     * @param action 全局动作
     * @return 已执行时为 true
     * @author Joker.X
     */
    override suspend fun performGlobalAction(action: AgentGlobalAction): Boolean =
        withContext(Dispatchers.Default) {
            val displayId = screen.awaitForAction().displayId
            // 虚拟屏上的返回走小窗会话注入；其余全局动作没有对应屏控制，沿用主屏通道。
            when (action) {
                AgentGlobalAction.BACK -> when {
                    displayId != Display.DEFAULT_DISPLAY -> AiDisplaySession.back()
                    else -> A11yRuntime.performActionBack()
                }

                AgentGlobalAction.HOME -> A11yRuntime.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_HOME,
                )

                AgentGlobalAction.RECENTS -> A11yRuntime.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_RECENTS,
                )

                AgentGlobalAction.NOTIFICATIONS -> A11yRuntime.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
                )

                AgentGlobalAction.QUICK_SETTINGS -> A11yRuntime.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS,
                )
            }
        }

    /**
     * 读取剪贴板文本。
     *
     * Android 10 起后台应用读取剪贴板受限，读取不到时按不可读处理，不区分空内容与权限拒绝。
     *
     * @return 读取结果
     * @author Joker.X
     */
    override suspend fun readClipboard(): AgentClipboardRead = withContext(Dispatchers.Default) {
        val manager = clipboardManager() ?: return@withContext AgentClipboardRead.Unavailable
        runCatching {
            val clip = manager.primaryClip
            if (clip == null || clip.itemCount == 0) {
                AgentClipboardRead.Empty
            } else {
                val text = clip.getItemAt(0)
                    ?.coerceToText(AppRuntimeContext.application)
                    ?.toString()
                    .orEmpty()
                if (text.isEmpty()) AgentClipboardRead.Empty else AgentClipboardRead.Text(text)
            }
        }.getOrElse { AgentClipboardRead.Unavailable }
    }

    /**
     * 写入剪贴板。
     *
     * @param text 文本内容
     * @return 写入成功时为 true
     * @author Joker.X
     */
    override suspend fun writeClipboard(text: String): Boolean = withContext(Dispatchers.Default) {
        val manager = clipboardManager() ?: return@withContext false
        runCatching {
            manager.setPrimaryClip(ClipData.newPlainText(CLIPBOARD_LABEL, text))
            true
        }.getOrDefault(false)
    }

    /**
     * 读取目标包名的窗口可见性。
     *
     * @param packageName 目标包名
     * @return 可见性
     * @author Joker.X
     */
    override suspend fun packageVisible(packageName: String): AgentPackageVisibility =
        when (A11yRuntime.packageWindowVisibility(packageName, screen.observe().displayId)) {
            PackageWindowVisibility.VISIBLE -> AgentPackageVisibility.VISIBLE
            PackageWindowVisibility.GONE -> AgentPackageVisibility.GONE
            PackageWindowVisibility.UNKNOWN -> AgentPackageVisibility.UNKNOWN
        }

    /**
     * 暂停指定时长。
     *
     * @param durationMs 暂停时长
     * @author Joker.X
     */
    override suspend fun pause(durationMs: Long) {
        delay(durationMs.coerceAtLeast(0L))
    }

    /**
     * 发出动作落点标记。
     *
     * 主屏模式由全屏轨迹层绘制，虚拟屏模式由小窗自己换算并绘制，两种模式都按目标屏坐标发出。
     *
     * @param points 目标屏坐标下的轨迹点
     * @param kind 动作类型说明
     * @author Joker.X
     */
    private fun emitMarker(points: List<Offset>, kind: String) {
        AppLogger.d("动作标记发出", "kind=", kind, "points=", points)
        AiActionMarkerBus.emit(AiActionMarker(points = points, label = "", kind = kind))
    }

    /**
     * 读取指定显示上的根节点。
     *
     * 主屏沿用活动窗口根节点，虚拟屏按屏号过滤窗口读取。
     *
     * @param displayId 目标显示
     * @return 根节点，读不到时为 null
     * @author Joker.X
     */
    private fun rootOn(displayId: Int): AccessibilityNodeInfo? =
        if (displayId == Display.DEFAULT_DISPLAY) {
            A11yRuntime.getRoot()
        } else {
            A11yRuntime.rootOn(displayId)
        }

    /**
     * 执行节点采集查询。
     *
     * 查询执行器忙时短间隔重试，避免与观察采集并发时把界面误判为不可用。
     *
     * @param displayId 目标显示
     * @return 节点采集结果
     * @author Joker.X
     */
    private suspend fun queryNodes(displayId: Int): A11yQueryResult<List<ScreenElement>> {
        repeat(QUERY_ATTEMPTS) { attempt ->
            val result = A11yRuntime.query { NodeExtractor.collect(rootOn(displayId)) }
            if (result !is A11yQueryResult.Busy) return result
            if (attempt < QUERY_ATTEMPTS - 1) delay(QUERY_RETRY_DELAY_MILLIS)
        }
        return A11yQueryResult.Busy
    }

    /**
     * 读取剪贴板服务。
     *
     * @return 剪贴板服务，不可用时为 null
     * @author Joker.X
     */
    private fun clipboardManager(): ClipboardManager? {
        val service = AppRuntimeContext.application
            .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        return service
    }

    /**
     * 判断节点是否为可输入控件。
     *
     * 部分应用使用自定义输入控件，节点的 isEditable 为 false，按标准输入控件类名兜底识别。
     *
     * @param node 节点
     * @return 可输入时为 true
     * @author Joker.X
     */
    private fun isEditableNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        val className = node.className?.toString().orEmpty()
        return className.contains("EditText") || className.contains("AutoCompleteTextView")
    }

    /**
     * 读取持有输入焦点的可编辑节点。
     *
     * @param root 根节点
     * @return 可编辑节点，没有输入焦点时为 null
     * @author Joker.X
     */
    private fun focusedEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { node -> isEditableNode(node) }

    /**
     * 按快照范围定位可编辑节点。
     *
     * @param root 根节点
     * @param target 目标节点
     * @return 可编辑节点，未命中时为 null
     * @author Joker.X
     */
    private fun findEditableAt(
        root: AccessibilityNodeInfo,
        target: AgentToolNode,
    ): AccessibilityNodeInfo? {
        val x = target.centerX.toInt()
        val y = target.centerY.toInt()
        val bounds = Rect()
        return findNode(root, depth = 0) { node ->
            if (!isEditableNode(node)) return@findNode false
            node.getBoundsInScreen(bounds)
            bounds.contains(x, y)
        }
    }

    /**
     * 查找界面内首个可编辑节点。
     *
     * @param root 根节点
     * @return 可编辑节点，未找到时为 null
     * @author Joker.X
     */
    private fun firstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        findNode(root, depth = 0) { node -> isEditableNode(node) }

    /**
     * 按条件深度优先查找节点。
     *
     * @param node 当前节点
     * @param depth 当前层级
     * @param matches 节点判定条件
     * @return 命中的节点，未命中时为 null
     * @author Joker.X
     */
    private fun findNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        matches: (AccessibilityNodeInfo) -> Boolean,
    ): AccessibilityNodeInfo? {
        if (depth > MAX_DEPTH) return null
        if (matches(node)) return node
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            findNode(child, depth + 1, matches)?.let { return it }
        }
        return null
    }

    /** 顶层辅助常量。 */
    private companion object {

        /** 单次点击的按压时长（毫秒）。 */
        const val TAP_DURATION_MILLIS = 1L

        /** 节点递归查找的最大层级。 */
        const val MAX_DEPTH = 30

        /** 节点采集查询的最大尝试次数。 */
        const val QUERY_ATTEMPTS = 3

        /** 节点采集查询重试间隔（毫秒）。 */
        const val QUERY_RETRY_DELAY_MILLIS = 20L

        /** 剪贴板条目标签。 */
        const val CLIPBOARD_LABEL = "DeftHand"

        /** 点击标记的动作类型说明。 */
        const val KIND_TAP = "点击"

        /** 滑动标记的动作类型说明。 */
        const val KIND_SWIPE = "滑动"

        /** 文本输入标记的动作类型说明。 */
        const val KIND_INPUT = "输入"
    }
}