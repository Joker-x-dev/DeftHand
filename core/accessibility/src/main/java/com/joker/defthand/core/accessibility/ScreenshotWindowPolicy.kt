package com.joker.defthand.core.accessibility

/**
 * 截图窗口类型。
 *
 * 窗口类型来自系统上报的窗口属性，用于按类型排除输入法、系统浮层等不应参与截图的窗口。
 *
 * @author Joker.X
 */
enum class ScreenshotWindowKind {

    /** 应用窗口。 */
    APPLICATION,

    /** 输入法窗口。 */
    INPUT_METHOD,

    /** 系统窗口，例如状态栏与系统弹层。 */
    SYSTEM,

    /** 无障碍覆盖层窗口。 */
    ACCESSIBILITY_OVERLAY,

    /** 其它类型窗口。 */
    OTHER,
}

/**
 * 单个窗口参与截图判定所需的属性。
 *
 * @param windowId 窗口标识
 * @param kind 窗口类型
 * @param active 窗口是否为当前活动窗口
 * @param focused 窗口是否持有输入焦点
 * @param resolvedPackage 窗口所属包名，无法读取根节点时为 null
 * @param layer 窗口层级，数值越大越靠上
 * @author Joker.X
 */
data class ScreenshotWindowFacts(
    val windowId: Int,
    val kind: ScreenshotWindowKind,
    val active: Boolean,
    val focused: Boolean,
    val resolvedPackage: String?,
    val layer: Int = 0,
)

/**
 * 截图窗口判定结果。
 *
 * @author Joker.X
 */
enum class ScreenshotDecision {

    /** 采集该窗口。 */
    CAPTURE,

    /** 排除该窗口。 */
    EXCLUDE,

    /** 无法确认窗口归属，截图必须阻断。 */
    BLOCK_UNKNOWN,
}

/**
 * 整屏截图判定汇总。
 *
 * @param decision 整屏截图判定
 * @param decisions 窗口标识到单个窗口判定的映射
 * @author Joker.X
 */
data class ScreenshotWindowPlan(
    val decision: ScreenshotDecision,
    val decisions: Map<Int, ScreenshotDecision>,
) {

    /** 参与截图的窗口标识。 */
    val captureWindowIds: List<Int>
        get() = decisions.filterValues { it == ScreenshotDecision.CAPTURE }.keys.toList()

    /** 需要排除的窗口标识。 */
    val excludedWindowIds: List<Int>
        get() = decisions.filterValues { it == ScreenshotDecision.EXCLUDE }.keys.toList()

    /** 无法确认归属的窗口标识。 */
    val unknownWindowIds: List<Int>
        get() = decisions.filterValues { it == ScreenshotDecision.BLOCK_UNKNOWN }.keys.toList()
}

/**
 * 截图窗口策略。
 *
 * 判定的目标是让截图内容与调用方认定的窗口范围一致：本应用的无障碍覆盖层与显式排除的窗口
 * 不参与截图；只要存在归属未知且可能处于前景的窗口，整屏截图就无法保证安全，按阻断处理。
 *
 * 排除集合非空时才会启用归属未知的阻断判定；没有排除需求时所有可读窗口都按采集处理。
 *
 * @author Joker.X
 */
object ScreenshotWindowPolicy {

    /**
     * 判定单个窗口是否参与截图。
     *
     * @param facts 窗口属性
     * @param ownPackage 本应用包名，用于识别本应用的无障碍覆盖层
     * @param excludedPackages 需要排除的包名集合
     * @param excludedKinds 需要排除的窗口类型集合
     * @return 窗口判定结果
     * @author Joker.X
     */
    fun decide(
        facts: ScreenshotWindowFacts,
        ownPackage: String,
        excludedPackages: Set<String> = emptySet(),
        excludedKinds: Set<ScreenshotWindowKind> = emptySet(),
    ): ScreenshotDecision {
        if (facts.kind == ScreenshotWindowKind.ACCESSIBILITY_OVERLAY && facts.resolvedPackage == ownPackage) {
            return ScreenshotDecision.EXCLUDE
        }
        if (facts.resolvedPackage != null && facts.resolvedPackage in excludedPackages) {
            return ScreenshotDecision.EXCLUDE
        }
        if (facts.kind in excludedKinds) return ScreenshotDecision.EXCLUDE
        if (
            excludedPackages.isNotEmpty() &&
            facts.resolvedPackage.isNullOrBlank() &&
            (facts.kind == ScreenshotWindowKind.APPLICATION || facts.active || facts.focused)
        ) {
            return ScreenshotDecision.BLOCK_UNKNOWN
        }
        return ScreenshotDecision.CAPTURE
    }

    /**
     * 汇总整屏截图判定。
     *
     * 任一窗口归属未知时整屏判定为 [ScreenshotDecision.BLOCK_UNKNOWN]；
     * 没有任何可采集窗口时判定为 [ScreenshotDecision.EXCLUDE]；其余情况判定为
     * [ScreenshotDecision.CAPTURE]。
     *
     * @param windows 当前全部窗口属性
     * @param ownPackage 本应用包名
     * @param excludedPackages 需要排除的包名集合
     * @param excludedKinds 需要排除的窗口类型集合
     * @return 整屏截图判定
     * @author Joker.X
     */
    fun plan(
        windows: List<ScreenshotWindowFacts>,
        ownPackage: String,
        excludedPackages: Set<String> = emptySet(),
        excludedKinds: Set<ScreenshotWindowKind> = emptySet(),
    ): ScreenshotWindowPlan {
        val decisions = windows.associate { window ->
            window.windowId to decide(window, ownPackage, excludedPackages, excludedKinds)
        }
        val decision = when {
            decisions.values.any { it == ScreenshotDecision.BLOCK_UNKNOWN } -> ScreenshotDecision.BLOCK_UNKNOWN
            decisions.values.none { it == ScreenshotDecision.CAPTURE } -> ScreenshotDecision.EXCLUDE
            else -> ScreenshotDecision.CAPTURE
        }
        return ScreenshotWindowPlan(decision = decision, decisions = decisions)
    }
}
