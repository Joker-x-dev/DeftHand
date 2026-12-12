package com.joker.defthand.core.accessibility

/**
 * 无障碍节点稳定标识。
 *
 * 节点引用会在系统回收事件后失效，同一界面元素在重新查询时会得到新的节点实例；
 * 标识用窗口、包名、类名与内容指纹描述节点，供跨查询判断两个节点是否仍是同一元素。
 *
 * @param uniqueId 节点唯一标识，低版本系统或节点不支持时为空
 * @param windowId 节点所属窗口标识
 * @param packageName 节点所属包名
 * @param className 节点类名
 * @param viewId 节点资源 ID 的完整名称
 * @param text 节点文本，已截断到 [A11Y_IDENTITY_TEXT_LIMIT]
 * @param description 节点内容描述，已截断到 [A11Y_IDENTITY_TEXT_LIMIT]
 * @param password 节点是否为密码输入框
 * @author Joker.X
 */
data class A11yNodeIdentity(
    val uniqueId: String,
    val windowId: Int,
    val packageName: String,
    val className: String,
    val viewId: String,
    val text: String,
    val description: String,
    val password: Boolean,
) {

    /**
     * 标识是否具备可区分的内容。
     *
     * 唯一标识、文本与内容描述都为空时，标识只能证明节点类型，不能证明节点身份。
     */
    val strong: Boolean
        get() = uniqueId.isNotBlank() || text.isNotBlank() || description.isNotBlank()

    /**
     * 判断两个标识是否描述同一节点。
     *
     * 资源 ID 只在双方都提供时参与比较；文本与内容描述始终参与比较，
     * 因为唯一标识只能证明仍是同一虚拟节点，不能证明节点当前表达的动作语义未变。
     *
     * @param refreshed 重新读取到的标识
     * @return 描述同一节点时为 true
     * @author Joker.X
     */
    fun matches(refreshed: A11yNodeIdentity): Boolean {
        if (windowId != refreshed.windowId) return false
        if (packageName != refreshed.packageName) return false
        if (className != refreshed.className) return false
        if (password != refreshed.password) return false
        if (uniqueId != refreshed.uniqueId) return false
        if (viewId.isNotBlank() && viewId != refreshed.viewId) return false
        if (text != refreshed.text) return false
        if (description != refreshed.description) return false
        return true
    }
}

/**
 * 节点标识的新鲜度策略。
 *
 * 窗口内容变化后，只有真正稳定且在观察范围内可证明唯一的标识才能跳过内容代际校验；
 * 截断的快照无法证明文本指纹在窗口其余部分不存在重复项。
 *
 * @author Joker.X
 */
object A11yIdentityFreshnessPolicy {

    /**
     * 判断节点标识能否跳过内容变化校验。
     *
     * @param hasUniqueId 标识是否来自节点的唯一标识
     * @param snapshotTruncated 快照是否被截断
     * @param identityMatchCount 观察范围内同标识的节点数量
     * @return 可以跳过时为 true
     * @author Joker.X
     */
    fun canBypassContentChange(
        hasUniqueId: Boolean,
        snapshotTruncated: Boolean,
        identityMatchCount: Int,
    ): Boolean = identityMatchCount == 1 && (hasUniqueId || !snapshotTruncated)
}

/** 节点标识保留的文本长度上限。 */
const val A11Y_IDENTITY_TEXT_LIMIT: Int = 120
