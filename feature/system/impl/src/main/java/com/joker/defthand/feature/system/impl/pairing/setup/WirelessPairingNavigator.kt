package com.joker.defthand.feature.system.impl.pairing.setup

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.graphics.Rect
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.accessibility.breadthFirst
import com.joker.defthand.core.accessibility.selfAndAncestors
import com.joker.defthand.feature.system.impl.pairing.SystemPickers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 无线调试页面自动导航。
 *
 * 用户发起配对后打开无线调试开关与配对窗口，系统 WLAN 提示由用户确认；
 * 页面识别与点击策略沿用成熟实现，适配不同厂商的设置布局。
 *
 * @author Joker.X
 */
internal object WirelessPairingNavigator {
    private const val TIMEOUT_MS = 60_000L
    private const val CHECK_INTERVAL_MS = 400L
    private const val SWITCH_SETTLE_MS = 1_200L
    private const val SCROLL_INTERVAL_MS = 700L
    private const val MAX_NODES = 400
    private const val MAX_SCROLLS = 10
    private const val MAX_ROW_NODES = 24
    private const val MAX_CLICK_ATTEMPTS = 2

    private val developerTitles = setOf("Developer options", "开发者选项", "开发人员选项", "開發人員選項", "開發者選項")
    private val wirelessTitles = setOf("Wireless debugging", "无线调试", "無線偵錯", "無線除錯", "無線調試")
    private val wirelessSwitchTitles = setOf("Enable wireless debugging", "Use wireless debugging", "启用无线调试", "啟用無線偵錯", "啟用無線調試")
    private val pairingTitles = setOf("Pair device with pairing code", "使用配对码配对设备", "输入配对码配对设备", "使用配對碼配對裝置")
    private val switchIds = setOf("android:id/switch_widget", "android:id/checkbox")
    private val dialogIds = setOf("alertTitle", "button1", "button2")
    private val consentPackages = setOf("android", "com.android.systemui")

    /**
     * 打开无线调试配对窗口。
     *
     * @param context 上下文
     * @param layout 无线调试页面布局
     * @param onConfirmation 系统弹窗展示状态回调
     * @return 配对窗口已打开时为 true
     * @author Joker.X
     */
    suspend fun openPairing(
        context: Context,
        layout: WirelessSetupLayout,
        onConfirmation: (Boolean) -> Unit,
    ): Boolean = withContext(Dispatchers.Main.immediate) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext false
        val service = A11yRuntime.service ?: return@withContext false
        val pm = context.packageManager
        val settings = SystemPickers.trustedSettingsPackage(pm) ?: return@withContext false
        val settingsResources = runCatching { pm.getResourcesForApplication(settings) }.getOrNull()
        val developerLabels = developerTitles + settingsResources.strings(settings, "development_settings_title")
        val wirelessLabels = wirelessTitles + settingsResources.strings(settings, "enable_adb_wireless", "adb_wireless_settings")
        val switchLabels = wirelessLabels + wirelessSwitchTitles + settingsResources.strings(settings, "wireless_debugging_main_switch_title")
        val pairingLabels = pairingTitles + settingsResources.strings(settings, "adb_pair_method_code_title")
        var settingsSeen = false
        var wirelessAttempts = 0
        var wirelessSwitchTapped = false
        var switchWindow: Int? = null
        var pairingRowVisible = false
        var pairingAttempts = 0
        var scrolls = 0
        withTimeoutOrNull(TIMEOUT_MS) {
            delay(CHECK_INTERVAL_MS)
            while (A11yRuntime.service === service) {
                val window = focusedApplicationWindow()
                val root = runCatching { window?.root }.getOrNull()
                val foregroundPackage = root?.packageName?.toString()
                if (settingsSeen && foregroundPackage != null && foregroundPackage != settings && foregroundPackage !in consentPackages) {
                    return@withTimeoutOrNull false
                }
                val nodes = if (root != null && foregroundPackage == settings) {
                    settingsSeen = true
                    settingsNodes(root, settings)
                } else {
                    emptyList()
                }
                // 部分厂商把确认框和设置页放进同一窗口，等待用户点击后再继续查找配对入口。
                val hasDialog = nodes.any { it.isDialogControl() }
                onConfirmation(hasDialog || foregroundPackage in consentPackages || settingsSeen && wirelessSwitchTapped && nodes.isEmpty())
                if (nodes.isEmpty() || hasDialog) {
                    pairingRowVisible = false
                    switchWindow = null
                    delay(CHECK_INTERVAL_MS)
                    continue
                }

                val title = window?.title?.toString()?.trim()
                val developerPage = matchesHeading(title, nodes, developerLabels)
                val wirelessPage = !developerPage && matchesHeading(title, nodes, wirelessLabels)
                val enabled = runCatching { DeveloperSettings.wirelessDebugging(context.contentResolver) }.getOrNull()
                val wirelessRow = if (developerPage) findRow(nodes, settings, wirelessLabels, "toggle_adb_wireless") else null
                val wirelessLabel = if (developerPage) findLabel(nodes, wirelessLabels) else null
                val listSwitch = layout == WirelessSetupLayout.DeveloperOptionsSwitch && developerPage
                if (!wirelessSwitchTapped && enabled == false) {
                    val toggle = when {
                        listSwitch -> findListSwitch(wirelessRow, wirelessLabel, settings, switchLabels)
                        wirelessPage -> findOffSwitch(nodes.asSequence(), switchLabels, allowUnlabelled = layout != WirelessSetupLayout.Standard)
                        else -> null
                    }
                    if (toggle != null) {
                        if (switchWindow != toggle.windowId) {
                            switchWindow = toggle.windowId
                            delay(SWITCH_SETTLE_MS)
                            continue
                        }
                        wirelessSwitchTapped = true
                        tapWirelessSwitch(toggle, settings)
                        delay(CHECK_INTERVAL_MS)
                        continue
                    }
                    switchWindow = null
                }

                val pairingRow = if (wirelessPage && enabled == true) {
                    findRow(nodes, settings, pairingLabels, "adb_pair_method_code_pref") ?: findLabel(nodes, pairingLabels)
                } else {
                    null
                }
                // 开关变化期间设置页可能先刷新再弹出 WLAN 确认框，等待配对入口稳定后再点击。
                if (pairingRow != null && pairingRowVisible) {
                    val clicked = pairingRow.runAction(AccessibilityNodeInfo.ACTION_CLICK) || tapVisibleNode(pairingRow)
                    if (clicked) return@withTimeoutOrNull true
                    if (++pairingAttempts == MAX_CLICK_ATTEMPTS) return@withTimeoutOrNull false
                }
                pairingRowVisible = pairingRow != null

                if (wirelessAttempts < MAX_CLICK_ATTEMPTS && developerPage) {
                    if (wirelessRow != null || wirelessLabel != null) {
                        if (!listSwitch || enabled == true) {
                            wirelessAttempts++
                            val opened = if (wirelessRow?.hasSeparateSwitch(settings, wirelessLabels) == true) {
                                wirelessRow.runAction(AccessibilityNodeInfo.ACTION_CLICK)
                            } else if (layout != WirelessSetupLayout.Standard) {
                                wirelessLabel != null && tapVisibleNode(wirelessLabel)
                            } else false
                            if (opened) wirelessAttempts = MAX_CLICK_ATTEMPTS
                        }
                    } else if (scrolls < MAX_SCROLLS) {
                        val list = nodes.firstOrNull { it.isScrollable && it.canScrollForward() }
                        if (list != null) {
                            scrolls++
                            if (!list.runAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) scrolls = MAX_SCROLLS
                            delay(SCROLL_INTERVAL_MS)
                            continue
                        }
                    }
                }
                delay(CHECK_INTERVAL_MS)
            }
            false
        } ?: false
    }

    /**
     * 读取系统设置中的字符串资源。
     *
     * @param settings 系统设置包名
     * @param names 资源名
     * @return 非空字符串列表
     * @author Joker.X
     */
    @SuppressLint("DiscouragedApi")
    private fun Resources?.strings(settings: String, vararg names: String): List<String> {
        val resources = this ?: return emptyList()
        return names.mapNotNull { name ->
            runCatching {
                val id = resources.getIdentifier(name, "string", settings)
                if (id == 0) null else resources.getString(id).trim().takeIf(String::isNotEmpty)
            }.getOrNull()
        }
    }

    /**
     * 读取当前焦点应用窗口。
     *
     * @return 焦点应用窗口，无法读取时为 null
     * @author Joker.X
     */
    private fun focusedApplicationWindow(): AccessibilityWindowInfo? {
        val window = A11yRuntime.windowsOn(Display.DEFAULT_DISPLAY)
            .filter { it.isActive || it.isFocused }
            .maxByOrNull { it.layer } ?: return null
        return window.takeIf { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive && it.isFocused }
    }

    /**
     * 读取系统设置窗口内的可见节点。
     *
     * @param root 窗口根节点
     * @param settings 系统设置包名
     * @return 可见节点列表
     * @author Joker.X
     */
    private fun settingsNodes(root: AccessibilityNodeInfo, settings: String): List<AccessibilityNodeInfo> =
        runCatching {
            root.breadthFirst(MAX_NODES).filter { it.isVisibleToUser && it.packageName?.toString() == settings }.toList()
        }.getOrDefault(emptyList())

    /**
     * 查找关闭状态的无线调试开关。
     *
     * @param nodes 节点序列
     * @param titles 开关标签
     * @param allowUnlabelled 是否允许无标签的唯一开关
     * @return 关闭状态的开关节点
     * @author Joker.X
     */
    private fun findOffSwitch(nodes: Sequence<AccessibilityNodeInfo>, titles: Set<String>, allowUnlabelled: Boolean): AccessibilityNodeInfo? = runCatching {
        val switches = nodes.filter {
            it.isVisibleToUser && it.isEnabled && it.isCheckable && !it.isChecked &&
                (it.className?.endsWith("Switch") == true || it.viewIdResourceName in switchIds)
        }.toList()
        val labelled = switches.filter { it.matches(titles) || it.viewIdResourceName in switchIds }
        if (labelled.isEmpty() && allowUnlabelled) switches.singleOrNull() else labelled.singleOrNull()
    }.getOrNull()

    /**
     * 查找列表行中的无线调试开关。
     *
     * @param row 列表行节点
     * @param label 标签节点
     * @param settings 系统设置包名
     * @param titles 开关标签
     * @return 关闭状态的开关节点
     * @author Joker.X
     */
    private fun findListSwitch(
        row: AccessibilityNodeInfo?,
        label: AccessibilityNodeInfo?,
        settings: String,
        titles: Set<String>,
    ): AccessibilityNodeInfo? {
        val own = row?.let { findOffSwitch(it.breadthFirst(MAX_ROW_NODES), titles, allowUnlabelled = true) }
        if (own != null) return own
        val anchor = label ?: return null
        val bounds = Rect().also(anchor::getBoundsInScreen)
        val adjacent = anchor.selfAndAncestors(2).last().breadthFirst(MAX_ROW_NODES).filter {
            it.packageName?.toString() == settings && Rect().also(it::getBoundsInScreen).exactCenterY() in bounds.top.toFloat()..bounds.bottom.toFloat()
        }
        return findOffSwitch(adjacent, titles, allowUnlabelled = false)
    }

    /**
     * 点击无线调试开关。
     *
     * @param toggle 开关节点
     * @param settings 系统设置包名
     * @return 点击成功时为 true
     * @author Joker.X
     */
    private suspend fun tapWirelessSwitch(toggle: AccessibilityNodeInfo, settings: String): Boolean {
        if (focusedApplicationWindow()?.id != toggle.windowId || !toggle.refresh() || toggle.isChecked || !toggle.isEnabled) return false
        // OriginOS 通过开关可见子节点分发触摸事件，即使行节点声明了 ACTION_CLICK。
        val touchTarget = toggle.breadthFirst(MAX_ROW_NODES).singleOrNull {
            it.packageName?.toString() == settings && it.viewIdResourceName == "$settings:id/switch_btn" &&
                it.isVisibleToUser && it.isEnabled
        }
        if (touchTarget != null) return tapVisibleNode(touchTarget)
        return toggle.runAction(AccessibilityNodeInfo.ACTION_CLICK) || tapVisibleNode(toggle)
    }

    /**
     * 按节点可见坐标执行点按。
     *
     * @param node 目标节点
     * @return 点击成功时为 true
     * @author Joker.X
     */
    private suspend fun tapVisibleNode(node: AccessibilityNodeInfo): Boolean {
        val window = focusedApplicationWindow() ?: return false
        if (window.id != node.windowId || !node.refresh() || !node.isVisibleToUser || !node.isEnabled) return false
        val root = window.root ?: return false
        val settings = node.packageName?.toString() ?: return false
        if (settingsNodes(root, settings).any { it.isDialogControl() }) return false
        val bounds = Rect().also(node::getBoundsInScreen)
        if (bounds.isEmpty) return false
        return A11yRuntime.taps(Display.DEFAULT_DISPLAY, bounds.exactCenterX(), bounds.exactCenterY(), count = 1, holdMs = 50, gapMs = 0)
    }

    /**
     * 查找可点击的设置行。
     *
     * @param nodes 节点列表
     * @param settings 系统设置包名
     * @param titles 行标签
     * @param resourceName 资源名
     * @return 可点击行节点
     * @author Joker.X
     */
    private fun findRow(
        nodes: List<AccessibilityNodeInfo>,
        settings: String,
        titles: Set<String>,
        resourceName: String,
    ): AccessibilityNodeInfo? = runCatching {
        nodes.asSequence()
            .filter { it.isEnabled && !it.isSwitch() && (it.viewIdResourceName == "$settings:id/$resourceName" || it.matches(titles)) }
            .mapNotNull { node ->
                node.selfAndAncestors(3).firstOrNull {
                    it.packageName?.toString() == settings && it.isVisibleToUser && it.isEnabled && it.isClickable && !it.isSwitch()
                }
            }
            .distinct().take(2).toList().singleOrNull()
    }.getOrNull()

    /** 判断节点文本或描述是否匹配标签集合。 */
    private fun AccessibilityNodeInfo.matches(titles: Set<String>): Boolean = titles.any {
        it.equals(text?.toString()?.trim(), ignoreCase = true) ||
            it.equals(contentDescription?.toString()?.trim(), ignoreCase = true)
    }

    /** 判断节点是否属于系统弹窗控件。 */
    private fun AccessibilityNodeInfo.isDialogControl(): Boolean = viewIdResourceName?.substringAfterLast('/') in dialogIds

    /** 查找唯一匹配标签的文本节点。 */
    private fun findLabel(nodes: List<AccessibilityNodeInfo>, labels: Set<String>): AccessibilityNodeInfo? =
        nodes.singleOrNull { it.className == "android.widget.TextView" && it.isEnabled && it.matches(labels) }

    /** 判断页面标题或非可点击文本是否匹配标题集合。 */
    private fun matchesHeading(title: String?, nodes: List<AccessibilityNodeInfo>, labels: Set<String>): Boolean =
        title in labels || nodes.any { node -> node.matches(labels) && node.selfAndAncestors(3).none { it.isClickable || it.isCheckable } }

    /** 判断节点是否为开关控件。 */
    private fun AccessibilityNodeInfo.isSwitch(): Boolean =
        isCheckable || className?.endsWith("Switch") == true || viewIdResourceName in switchIds

    /** 判断列表行内是否包含独立可点击开关。 */
    private fun AccessibilityNodeInfo.hasSeparateSwitch(settings: String, titles: Set<String>): Boolean = runCatching {
        breadthFirst(MAX_ROW_NODES).drop(1).any {
            it.packageName?.toString() == settings && it.isVisibleToUser && it.isSwitch() && it.isClickable &&
                (it.matches(titles) || it.viewIdResourceName in switchIds)
        }
    }.getOrDefault(false)

    /** 判断节点是否支持向前滚动。 */
    private fun AccessibilityNodeInfo.canScrollForward(): Boolean =
        actionList.any { it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD }

    /** 安全执行节点动作。 */
    private fun AccessibilityNodeInfo.runAction(action: Int): Boolean = runCatching { performAction(action) }.getOrDefault(false)
}
