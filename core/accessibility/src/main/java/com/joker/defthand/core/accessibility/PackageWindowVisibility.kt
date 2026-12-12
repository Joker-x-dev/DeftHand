package com.joker.defthand.core.accessibility

import android.view.accessibility.AccessibilityWindowInfo

/**
 * 包窗口可见性。
 *
 * 查询可能因主线程等待或通道失效而无法完成，未知不能等同于窗口消失，
 * 因此可见性保留独立的未知状态。
 *
 * @author Joker.X
 */
enum class PackageWindowVisibility {

    /** 目标包名存在可读窗口。 */
    VISIBLE,

    /** 全部可读窗口都不属于目标包名，且没有归属未知的前景窗口。 */
    GONE,

    /** 查询未完成或存在归属未知的前景窗口。 */
    UNKNOWN,
}

/**
 * 单个窗口用于包可见性判定的属性。
 *
 * @param rootAvailable 窗口根节点是否可读取
 * @param packageName 窗口所属包名，根节点可读但包名缺失时为 null
 * @param isApplicationWindow 窗口是否为应用窗口
 * @param active 窗口是否为当前活动窗口
 * @param focused 窗口是否持有输入焦点
 * @author Joker.X
 */
data class PackageWindowFacts(
    val rootAvailable: Boolean,
    val packageName: String?,
    val isApplicationWindow: Boolean,
    val active: Boolean,
    val focused: Boolean,
)

/**
 * 判定包窗口可见性。
 *
 * 任一窗口根节点不可读取且该窗口可能处于前景时结果只能是 [PackageWindowVisibility.UNKNOWN]；
 * 只有全部窗口根节点可读、都不属于目标包名时才判定为 [PackageWindowVisibility.GONE]。
 *
 * @param packageName 目标包名
 * @param windows 窗口属性
 * @return 可见性
 * @author Joker.X
 */
fun resolvePackageWindowVisibility(
    packageName: String,
    windows: List<PackageWindowFacts>,
): PackageWindowVisibility {
    var inspectedRoot = false
    var hasUnknownRelevantWindow = false
    for (window in windows) {
        if (!window.rootAvailable) {
            if (window.isApplicationWindow || window.active || window.focused) {
                hasUnknownRelevantWindow = true
            }
            continue
        }
        inspectedRoot = true
        if (window.packageName == packageName) return PackageWindowVisibility.VISIBLE
    }
    return if (inspectedRoot && !hasUnknownRelevantWindow) {
        PackageWindowVisibility.GONE
    } else {
        PackageWindowVisibility.UNKNOWN
    }
}

/**
 * 读取窗口用于包可见性判定的属性。
 *
 * @return 窗口属性
 * @author Joker.X
 */
internal fun AccessibilityWindowInfo.toPackageWindowFacts(): PackageWindowFacts {
    val root = runCatching { root }.getOrNull()
    return PackageWindowFacts(
        rootAvailable = root != null,
        packageName = root?.packageName?.toString(),
        isApplicationWindow = type == AccessibilityWindowInfo.TYPE_APPLICATION,
        active = isActive,
        focused = isFocused,
    )
}
