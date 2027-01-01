package com.joker.defthand.feature.system.impl.pairing.setup

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Rect
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.accessibility.breadthFirst
import com.joker.defthand.core.accessibility.selfAndAncestors
import com.joker.defthand.feature.system.impl.pairing.SystemPickers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 开发者选项自动引导。
 *
 * 在用户明确发起配对后，通过无障碍读取系统设置页面并完成点击；所有阈值与标签沿用成熟方案，
 * 遇到未识别的系统界面或系统弹窗时交回用户手动确认。
 *
 * @author Joker.X
 */
internal object DeveloperOptionsNavigator {
    private const val TIMEOUT_MS = 60_000L
    private const val WINDOW_DELAY_MS = 350L
    private const val TAP_DELAY_MS = 200L
    private const val SCROLL_DELAY_MS = 600L
    private const val MAX_NODES = 400
    private const val MAX_SCROLLS = 6

    /** 翻到底仍找不到目标项时，再检查若干次即判定失败并交回手动操作。 */
    private const val MAX_IDLE_CHECKS = 4

    private val aboutTitles = setOf(
        "About phone", "About device", "About tablet", "About emulated device",
        "关于手机", "关于本机", "关于设备", "关于平板电脑", "關於手機", "關於裝置",
    )
    private val developerTitles = setOf("Developer options", "开发者选项", "开发人员选项", "開發人員選項", "開發者選項")
    private val usbDebuggingTitles = setOf("USB debugging", "USB 调试", "USB 偵錯", "USB 除錯", "USB 調試")
    private val systemPromptPackages = setOf("android", "com.android.systemui")
    private val modalIds = setOf("alertTitle", "button1", "button2", "password_entry", "pinEntry", "lockPattern", "lockPatternView", "lock_password")

    /**
     * 将 Intent 绑定到系统设置应用，解析失败时保留手动兜底。
     *
     * @param context 上下文
     * @param intent 原始 Intent
     * @return 绑定系统设置包名后的 Intent，解析失败时为 null
     * @author Joker.X
     */
    fun trustedSettingsIntent(context: Context, intent: Intent): Intent? {
        val pm = context.packageManager
        val settings = SystemPickers.settingsPackage(pm) ?: return null
        val pinned = Intent(intent).setPackage(settings)
        val target = pm.resolveActivity(pinned, 0)?.activityInfo ?: return null
        if (!target.exported || target.packageName != settings) return null
        return pinned.takeIf { SystemPickers.systemPackage(pm, it) == settings }
    }

    /**
     * 打开 USB 调试开关并等待用户确认系统弹窗。
     *
     * @param context 上下文
     * @param onConfirmation 系统弹窗展示状态回调
     * @return 开关开启时为 true
     * @author Joker.X
     */
    suspend fun enableUsbDebugging(context: Context, onConfirmation: (Boolean) -> Unit): Boolean {
        val pm = context.packageManager
        val settings = SystemPickers.settingsPackage(pm) ?: return false
        val settingsResources = resources(pm, settings)
        val titles = developerTitles + settingsResources.strings(settings, "development_settings_title")
        val switchLabels = usbDebuggingTitles + settingsResources.strings(settings, "enable_adb")
        var tapped = false
        var scrolls = 0
        return awaitSettings(context, settings, onConfirmation = onConfirmation) { page ->
            if (!page.matchesHeading(titles)) return@awaitSettings false
            val enabled = runCatching { DeveloperSettings.usbDebugging(context.contentResolver) }.getOrNull()
                ?: return@awaitSettings false
            if (enabled) return@awaitSettings true
            if (!tapped) {
                val toggle = page.findOffSwitch(switchLabels, exactLabel = true)
                if (toggle != null) {
                    tapped = true
                    activate(toggle, settings)
                } else if (scrolls < MAX_SCROLLS && page.scrollForward()) {
                    scrolls++
                    delay(SCROLL_DELAY_MS)
                }
            }
            false
        }
    }

    /**
     * 判断系统设置是否位于前台。
     *
     * @return 当前前台应用为系统设置页时为 true
     * @author Joker.X
     */
    fun hasForegroundSettings(): Boolean {
        if (A11yRuntime.service == null) return false
        val settings = SystemPickers.settingsPackage(AppRuntimeContext.application.packageManager) ?: return false
        val frame = focusedApplication() ?: return false
        return frame.settingsPage(settings) != null
    }

    /**
     * 配对成功后等待系统设置页恢复焦点。
     *
     * @return 设置页恢复前台时为 true
     * @author Joker.X
     */
    suspend fun awaitSettingsAfterPairing(): Boolean {
        val context = AppRuntimeContext.application
        val settings = SystemPickers.settingsPackage(context.packageManager) ?: return false
        return awaitSettings(context, settings, timeoutMs = 2_000L, alreadyInSettings = true) { true }
    }

    /**
     * 在已打开的开发者选项或关于手机页面上执行自动引导。
     *
     * @param context 上下文
     * @param profile 机型引导配置
     * @param onConfirmation 系统弹窗展示状态回调
     * @return 开发者选项开启时为 true
     * @author Joker.X
     */
    suspend fun enable(
        context: Context,
        profile: DeveloperOptionsProfile,
        onConfirmation: (Boolean) -> Unit,
    ): Boolean = withContext(Dispatchers.Main.immediate) {
        val service = A11yRuntime.service ?: return@withContext false
        val pm = context.packageManager
        val settings = SystemPickers.settingsPackage(pm) ?: return@withContext false
        val settingsResources = resources(pm, settings)
        val aboutLabels = aboutTitles + settingsResources.strings(settings, "about_settings", "my_device_info", "device_info_settings")
        val developerLabels = developerTitles + settingsResources.strings(settings, "development_settings_title")
        val targetLabels = profile.targetLabels + settingsResources.strings(settings, *profile.targetResourceNames.toTypedArray())
        val targetIds = profile.targetResourceNames.mapTo(mutableSetOf()) { "$settings:id/$it" }
        val resolver = context.contentResolver
        val mayScrollOn = if (profile.start == DeveloperOptionsStart.DeveloperOptions) developerLabels else aboutLabels
        var onIntermediatePage = false
        var openedIntermediate = false
        var targetActions = 0
        var scrolls = 0
        var idleChecks = 0
        var settingsSeen = false

        withTimeoutOrNull(TIMEOUT_MS) {
            delay(WINDOW_DELAY_MS)
            while (A11yRuntime.service === service) {
                val enabled = runCatching { DeveloperSettings.developerOptions(resolver) }.getOrNull()
                    ?: return@withTimeoutOrNull false
                val frame = focusedApplication()
                if (frame != null && frame.isOtherApplication(settings, context.packageName, settingsSeen)) {
                    return@withTimeoutOrNull false
                }
                settingsSeen = settingsSeen || frame?.packageName == settings
                val page = frame?.settingsPage(settings)
                onConfirmation(frame?.packageName in systemPromptPackages || frame?.packageName == settings && page == null)
                if (page == null) {
                    delay(WINDOW_DELAY_MS)
                    continue
                }
                if (enabled) return@withTimeoutOrNull true
                if (openedIntermediate && !onIntermediatePage && page.matchesHeading(profile.intermediateLabels)) {
                    onIntermediatePage = true
                    scrolls = 0
                }

                val inExpectedPage = page.matchesHeading(if (onIntermediatePage) profile.intermediateLabels else mayScrollOn)
                if (!inExpectedPage || (openedIntermediate && !onIntermediatePage)) {
                    delay(WINDOW_DELAY_MS)
                    continue
                }

                if (profile.intermediateLabels.isNotEmpty() && !onIntermediatePage) {
                    val entry = page.findRow(profile.intermediateLabels, emptySet())
                    if (entry != null) {
                        openedIntermediate = true
                        if (!activate(entry, settings)) return@withTimeoutOrNull false
                        delay(WINDOW_DELAY_MS)
                        continue
                    }
                } else {
                    val maxActions = if (profile.action == DeveloperOptionsAction.TapVersion) profile.maxVersionTaps else 1
                    if (targetActions < maxActions) {
                        val target = when (profile.action) {
                            DeveloperOptionsAction.TapVersion -> page.findRow(targetLabels, targetIds)
                            DeveloperOptionsAction.EnableSwitch -> page.findOffSwitch(targetLabels)
                        }
                        if (target != null) {
                            targetActions++
                            if (!activate(target, settings)) return@withTimeoutOrNull false
                            delay(TAP_DELAY_MS)
                            continue
                        }
                    }
                }

                // 开始点击后节点缺失可能是密码或确认弹窗，等待实际开关出现，不操作该弹窗。
                if (targetActions == 0 && scrolls < MAX_SCROLLS && page.scrollForward()) {
                    scrolls++
                    delay(SCROLL_DELAY_MS)
                } else {
                    if (targetActions == 0 && ++idleChecks >= MAX_IDLE_CHECKS) return@withTimeoutOrNull false
                    delay(WINDOW_DELAY_MS)
                }
            }
            false
        } ?: false
    }

    /**
     * 等待系统设置页面满足指定条件。
     *
     * @param context 上下文
     * @param settings 系统设置包名
     * @param timeoutMs 超时毫秒数
     * @param alreadyInSettings 是否已处于系统设置页
     * @param onConfirmation 系统弹窗展示状态回调
     * @param ready 页面就绪判定
     * @return 条件满足时为 true
     * @author Joker.X
     */
    private suspend fun awaitSettings(
        context: Context,
        settings: String,
        timeoutMs: Long = TIMEOUT_MS,
        alreadyInSettings: Boolean = false,
        onConfirmation: (Boolean) -> Unit = {},
        ready: suspend (SettingsPage) -> Boolean,
    ): Boolean = withContext(Dispatchers.Main.immediate) {
        var settingsSeen = alreadyInSettings
        withTimeoutOrNull(timeoutMs) {
            delay(WINDOW_DELAY_MS)
            while (A11yRuntime.service != null) {
                val frame = focusedApplication()
                if (frame != null && frame.isOtherApplication(settings, context.packageName, settingsSeen)) {
                    return@withTimeoutOrNull false
                }
                settingsSeen = settingsSeen || frame?.packageName == settings
                val page = frame?.settingsPage(settings)
                onConfirmation(frame?.packageName in systemPromptPackages || frame?.packageName == settings && page == null)
                if (page != null && ready(page)) return@withTimeoutOrNull true
                delay(WINDOW_DELAY_MS)
            }
            false
        } ?: false
    }

    /**
     * 读取目标包名资源。
     *
     * @param pm 包管理器
     * @param settings 目标包名
     * @return 资源对象，读取失败时为 null
     * @author Joker.X
     */
    private fun resources(pm: PackageManager, settings: String): Resources? =
        runCatching { pm.getResourcesForApplication(settings) }.getOrNull()

    /**
     * 读取系统设置中的字符串资源。
     *
     * @param settings 系统设置包名
     * @param names 资源名
     * @return 非空字符串列表
     * @author Joker.X
     */
    @SuppressLint("DiscouragedApi")
    private fun Resources?.strings(settings: String, vararg names: String): List<String> = names.mapNotNull { name ->
        val resources = this ?: return@mapNotNull null
        runCatching {
            val id = resources.getIdentifier(name, "string", settings)
            if (id == 0) null else resources.getString(id).trim().takeIf(String::isNotEmpty)
        }.getOrNull()
    }

    /**
     * 读取当前焦点应用窗口。
     *
     * @return 焦点应用窗口，无法读取时为 null
     * @author Joker.X
     */
    private fun focusedApplication(): FocusedApplication? = runCatching {
        val window = A11yRuntime.windowsOn(Display.DEFAULT_DISPLAY)
            .filter { it.isActive || it.isFocused }
            .maxByOrNull { it.layer } ?: return@runCatching null
        if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION || !window.isActive || !window.isFocused) return@runCatching null
        val root = window.root ?: return@runCatching null
        val pkg = root.packageName?.toString() ?: return@runCatching null
        FocusedApplication(pkg, window.title?.toString(), root)
    }.getOrNull()

    /**
     * 激活目标节点，部分系统设置布局缺少 ACTION_CLICK 时按坐标点按。
     *
     * @param node 目标节点
     * @param settings 系统设置包名
     * @return 点击成功时为 true
     * @author Joker.X
     */
    private suspend fun activate(node: AccessibilityNodeInfo, settings: String): Boolean {
        if (node.isClickable && node.runAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val bounds = runCatching {
            val frame = focusedApplication() ?: return false
            if (frame.root.windowId != node.windowId || frame.settingsPage(settings) == null ||
                !node.refresh() || !node.isVisibleToUser || !node.isEnabled
            ) return false
            val rootBounds = Rect().also(frame.root::getBoundsInScreen)
            Rect().also(node::getBoundsInScreen).takeIf { it.intersect(rootBounds) && it.width() >= 2 && it.height() >= 2 }
        }.getOrNull() ?: return false
        return A11yRuntime.taps(Display.DEFAULT_DISPLAY, bounds.exactCenterX(), bounds.exactCenterY(), count = 1, holdMs = 50, gapMs = 0)
    }

    /** 当前焦点应用窗口信息。 */
    private class FocusedApplication(val packageName: String, val title: String?, val root: AccessibilityNodeInfo) {
        /** 判断当前窗口是否已离开系统设置且不属于允许的系统弹窗。 */
        fun isOtherApplication(settings: String, appPackage: String, settingsSeen: Boolean): Boolean =
            packageName != settings && packageName !in systemPromptPackages && (settingsSeen || packageName != appPackage)

        /** 解析系统设置页面，存在弹窗或非设置窗口时返回 null。 */
        fun settingsPage(settings: String): SettingsPage? = runCatching {
            if (packageName != settings) return@runCatching null
            val nodes = root.breadthFirst(MAX_NODES).filter { it.packageName?.toString() == settings && it.isVisibleToUser }.toList()
            if (nodes.isEmpty() || nodes.any { it.isModalControl() }) null else SettingsPage(settings, title, nodes)
        }.getOrNull()
    }

    /** 系统设置页面节点集合。 */
    private class SettingsPage(val pkg: String, val title: String?, val nodes: List<AccessibilityNodeInfo>) {
        /** 判断页面标题或非可点击文本是否匹配标题集合。 */
        fun matchesHeading(labels: Set<String>): Boolean = runCatching {
            title.matches(labels) || nodes.any { node ->
                node.matches(labels) && node.selfAndAncestors(3).none { it.isClickable || it.isCheckable }
            }
        }.getOrDefault(false)

        /** 查找可点击的设置行。 */
        fun findRow(labels: Set<String>, ids: Set<String>): AccessibilityNodeInfo? = runCatching {
            nodes.asSequence()
                .filter { it.isEnabled && !it.isCheckable && (it.matches(labels) || it.viewIdResourceName in ids) }
                .mapNotNull { node ->
                    node.selfAndAncestors(3).firstOrNull { it.clickableIn(pkg) && !it.isCheckable }
                        ?: node.takeIf { it.className == "android.widget.TextView" && it.matches(labels) }
                }
                .distinct().take(2).toList().singleOrNull()
        }.getOrNull()

        /** 查找处于关闭状态的可点击开关。 */
        fun findOffSwitch(labels: Set<String>, exactLabel: Boolean = false): AccessibilityNodeInfo? = runCatching {
            val switches = nodes.filter { it.clickableIn(pkg) && it.isCheckable && !it.isChecked && it.className?.endsWith("Switch") == true }
            switches.filter { node ->
                val relatedLabel = node.parent?.breadthFirst(12)?.any { label ->
                    label.packageName?.toString() == pkg && label.isVisibleToUser && !label.isCheckable && label.matches(labels)
                } == true
                node.matches(labels) || relatedLabel || !exactLabel && labels.any { node.contentDescription?.contains(it, ignoreCase = true) == true }
            }.singleOrNull()
        }.getOrNull()

        /** 向前滚动页面。 */
        fun scrollForward(): Boolean = runCatching {
            nodes.firstOrNull { node ->
                node.isEnabled && node.isScrollable && node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD }
            }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true
        }.getOrDefault(false)
    }

    /** 判断节点是否属于系统弹窗控件。 */
    private fun AccessibilityNodeInfo.isModalControl(): Boolean =
        isPassword || viewIdResourceName?.substringAfterLast('/') in modalIds

    /** 判断节点是否为指定包内可见且可点击的控件。 */
    private fun AccessibilityNodeInfo.clickableIn(pkg: String): Boolean =
        packageName?.toString() == pkg && isVisibleToUser && isEnabled && isClickable

    /** 判断节点文本或描述是否匹配标签集合。 */
    private fun AccessibilityNodeInfo.matches(labels: Set<String>): Boolean = text.matches(labels) || contentDescription.matches(labels)

    /** 判断文本是否匹配标签集合。 */
    private fun CharSequence?.matches(labels: Set<String>): Boolean = this != null && labels.any { it.equals(trim().toString(), ignoreCase = true) }

    /** 安全执行节点动作。 */
    private fun AccessibilityNodeInfo.runAction(action: Int): Boolean = runCatching { performAction(action) }.getOrDefault(false)
}
