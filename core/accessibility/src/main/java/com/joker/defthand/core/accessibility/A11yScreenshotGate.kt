package com.joker.defthand.core.accessibility

import android.graphics.Bitmap
import android.view.Display
import android.view.accessibility.AccessibilityWindowInfo

/**
 * 截图结果。
 *
 * @author Joker.X
 */
sealed interface A11yScreenshotResult {

    /**
     * 截图成功。
     *
     * @param bitmap 屏幕截图
     * @param plan 截图时的窗口判定，调用方可据此遮挡被排除窗口的区域
     * @author Joker.X
     */
    data class Captured(val bitmap: Bitmap, val plan: ScreenshotWindowPlan) : A11yScreenshotResult

    /**
     * 存在归属未知的窗口，截图被阻断。
     *
     * @param unknownWindowIds 无法确认归属的窗口标识
     * @author Joker.X
     */
    data class Blocked(val unknownWindowIds: List<Int>) : A11yScreenshotResult

    /** 没有可采集窗口。 */
    data object NoCapturableWindow : A11yScreenshotResult

    /** 无障碍查询未完成或截图失败。 */
    data object Unavailable : A11yScreenshotResult
}

/**
 * 无障碍截图入口。
 *
 * 截图前先读取窗口并按 [ScreenshotWindowPolicy] 判定，存在归属未知的窗口时不截图；
 * 判定结果随截图返回，调用方需要隐藏被排除窗口时不依赖重新读取窗口状态。
 *
 * 系统截图接口按整屏采集，无法在采集阶段剔除单个窗口。
 *
 * @author Joker.X
 */
object A11yScreenshotGate {

    /**
     * 读取指定显示上的窗口并生成截图判定。
     *
     * @param ownPackage 本应用包名
     * @param excludedPackages 需要排除的包名集合
     * @param excludedKinds 需要排除的窗口类型集合
     * @param displayId 显示标识，主屏为 DEFAULT_DISPLAY
     * @return 截图判定，无障碍查询未完成时为 null
     * @author Joker.X
     */
    suspend fun plan(
        ownPackage: String,
        excludedPackages: Set<String> = emptySet(),
        excludedKinds: Set<ScreenshotWindowKind> = emptySet(),
        displayId: Int = Display.DEFAULT_DISPLAY,
    ): ScreenshotWindowPlan? {
        val result = A11yRuntime.query {
            val windows = A11yRuntime.windowsOn(displayId).map { it.toScreenshotWindowFacts() }
            ScreenshotWindowPolicy.plan(windows, ownPackage, excludedPackages, excludedKinds)
        }
        return when (result) {
            is A11yQueryResult.Completed -> result.value
            is A11yQueryResult.Failed,
            A11yQueryResult.Busy,
            A11yQueryResult.TimedOut,
            A11yQueryResult.Closed -> null
        }
    }

    /**
     * 按窗口判定截取指定显示。
     *
     * @param ownPackage 本应用包名
     * @param excludedPackages 需要排除的包名集合
     * @param excludedKinds 需要排除的窗口类型集合
     * @param displayId 显示标识，主屏为 DEFAULT_DISPLAY
     * @return 截图结果
     * @author Joker.X
     */
    suspend fun capture(
        ownPackage: String,
        excludedPackages: Set<String> = emptySet(),
        excludedKinds: Set<ScreenshotWindowKind> = emptySet(),
        displayId: Int = Display.DEFAULT_DISPLAY,
    ): A11yScreenshotResult {
        val plan = plan(ownPackage, excludedPackages, excludedKinds, displayId)
            ?: return A11yScreenshotResult.Unavailable
        return when (plan.decision) {
            ScreenshotDecision.BLOCK_UNKNOWN -> A11yScreenshotResult.Blocked(plan.unknownWindowIds)
            ScreenshotDecision.EXCLUDE -> A11yScreenshotResult.NoCapturableWindow
            ScreenshotDecision.CAPTURE -> {
                val bitmap = A11yRuntime.screenshot()
                if (bitmap == null) {
                    A11yScreenshotResult.Unavailable
                } else {
                    A11yScreenshotResult.Captured(bitmap, plan)
                }
            }
        }
    }
}

/**
 * 读取窗口参与截图判定所需的属性。
 *
 * 根节点用于解析窗口包名；读取失败时包名按未知处理，由策略决定是否阻断。
 *
 * @return 窗口属性
 * @author Joker.X
 */
internal fun AccessibilityWindowInfo.toScreenshotWindowFacts(): ScreenshotWindowFacts {
    val root = runCatching { root }.getOrNull()
    return ScreenshotWindowFacts(
        windowId = id,
        kind = when (type) {
            AccessibilityWindowInfo.TYPE_APPLICATION -> ScreenshotWindowKind.APPLICATION
            AccessibilityWindowInfo.TYPE_INPUT_METHOD -> ScreenshotWindowKind.INPUT_METHOD
            AccessibilityWindowInfo.TYPE_SYSTEM -> ScreenshotWindowKind.SYSTEM
            AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY -> ScreenshotWindowKind.ACCESSIBILITY_OVERLAY
            else -> ScreenshotWindowKind.OTHER
        },
        active = isActive,
        focused = isFocused,
        resolvedPackage = root?.packageName?.toString(),
        layer = layer,
    )
}
