package com.joker.defthand.core.accessibility

import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlin.contracts.contract

/**
 * 无障碍节点与事件的扩展工具。
 *
 * 引擎需要在异步线程重复读取节点，而系统会在事件回收后使节点失效，因此为每个节点写入
 * 生成时间戳，并按是否包含文本使用不同的过期阈值。
 *
 * @author Joker.X
 */

/** 窗口状态变化事件类型。 */
const val STATE_CHANGED = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

/** 窗口内容变化事件类型。 */
const val CONTENT_CHANGED = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

/** 节点子节点数量上限，避免异常界面导致内存溢出。 */
const val MAX_CHILD_SIZE = 512

/** 节点遍历数量上限，避免异常界面导致内存溢出。 */
const val MAX_DESCENDANTS_SIZE = 4096

/** 节点生成时间在 extras 中的键名。 */
private const val A11Y_NODE_TIME_KEY = "generatedTime"

/** 节点是否包含可交互内容。 */
private val interestedEvents = STATE_CHANGED or CONTENT_CHANGED

/**
 * 读取事件源节点。
 *
 * 部分应用会在事件分发后清空事件对象，此时直接返回 null。
 *
 * @return 事件源节点，不可用时返回 null
 * @author Joker.X
 */
val AccessibilityEvent.safeSource: AccessibilityNodeInfo?
    get() = if (className == null) {
        null
    } else {
        try {
            source?.setGeneratedTime()
        } catch (e: Exception) {
            AppLogger.d("读取事件源节点失败", e)
            null
        }
    }

/**
 * 读取节点在当前应用内的视图 ID。
 *
 * @return 去掉包名前缀的视图 ID，不是本应用节点时返回 null
 * @author Joker.X
 */
fun AccessibilityNodeInfo.getVid(): CharSequence? {
    val id = viewIdResourceName ?: return null
    val appId = packageName ?: return null
    if (id.startsWith(appId) && id.startsWith(":id/", appId.length)) {
        return id.subSequence(appId.length + ":id/".length, id.length)
    }
    return null
}

/**
 * 记录节点生成时间。
 *
 * @return 节点自身
 * @author Joker.X
 */
fun AccessibilityNodeInfo.setGeneratedTime(): AccessibilityNodeInfo {
    extras.putLong(A11Y_NODE_TIME_KEY, System.currentTimeMillis())
    return this
}

/**
 * 判断节点是否已过期。
 *
 * @param expiryMillis 过期阈值
 * @return 已过期时为 true
 * @author Joker.X
 */
fun AccessibilityNodeInfo.isExpired(expiryMillis: Long): Boolean {
    val generatedTime = extras.getLong(A11Y_NODE_TIME_KEY, -1)
    if (generatedTime == -1L) return true
    return System.currentTimeMillis() - generatedTime > expiryMillis
}

/**
 * 读取节点的稳定标识。
 *
 * 文本与内容描述截断到 [A11Y_IDENTITY_TEXT_LIMIT] 个字符，避免长文本让标识比较失去区分度；
 * 显示提示文本的输入框按空文本处理，避免把提示语当成用户内容。
 *
 * @return 节点标识
 * @author Joker.X
 */
fun AccessibilityNodeInfo.toA11yNodeIdentity(): A11yNodeIdentity {
    val nodeUniqueId =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) uniqueId.orEmpty() else ""
    return A11yNodeIdentity(
        uniqueId = nodeUniqueId,
        windowId = windowId,
        packageName = packageName?.toString().orEmpty(),
        className = className?.toString().orEmpty(),
        viewId = viewIdResourceName.orEmpty(),
        text = (if (isShowingHintText) "" else text?.toString().orEmpty()).take(A11Y_IDENTITY_TEXT_LIMIT),
        description = contentDescription?.toString().orEmpty().take(A11Y_IDENTITY_TEXT_LIMIT),
        password = isPassword,
    )
}

/** 节点是否处于选中状态，兼容 Android 16 起的三态选中值。 */
val AccessibilityNodeInfo.compatChecked: Boolean?
    get() = if (android.os.Build.VERSION.SDK_INT >= 36) {
        when (checked) {
            AccessibilityNodeInfo.CHECKED_STATE_TRUE -> true
            AccessibilityNodeInfo.CHECKED_STATE_FALSE -> false
            else -> null
        }
    } else {
        @Suppress("DEPRECATION")
        isChecked
    }

/**
 * 判断事件是否为引擎关心的事件。
 *
 * @return 关心时为 true
 * @author Joker.X
 */
fun AccessibilityEvent?.isUseful(): Boolean {
    contract {
        returns(true) implies (this@isUseful != null)
    }
    return this != null && packageName != null && className != null &&
        eventType and interestedEvents != 0
}

/**
 * 引擎使用的事件快照。
 *
 * 系统可能在其他线程清空原始事件对象，因此提前保存必要字段。
 * 注意：不持有原始 [AccessibilityEvent] 引用，避免事件对象在队列中滞留导致内存泄漏。
 * 系统事件包含大量 Parcel 数据（文本、描述等），长时间持有会加剧内存碎片。
 *
 * @param type 事件类型
 * @param time 事件接收时间
 * @param appId 事件所属应用包名
 * @param name 事件所属界面或类名
 * @param source 事件源节点，提前捕获；不可用时为 null
 * @author Joker.X
 */
data class A11yEvent(
    val type: Int,
    val time: Long,
    val appId: String,
    val name: String,
    val source: AccessibilityNodeInfo? = null,
) {
    /** 事件源节点，等价于原始事件的 safeSource。 */
    val safeSource: AccessibilityNodeInfo? get() = source

    /**
     * 判断是否为同一类事件。
     *
     * @param other 另一个事件
     * @return 类型、应用与界面都相同时为 true
     * @author Joker.X
     */
    fun sameAs(other: A11yEvent): Boolean {
        if (other === this) return true
        return type == other.type && appId == other.appId && name == other.name
    }
}

/**
 * 将系统事件转换为引擎事件。
 *
 * 只提取必要字段，不持有原始事件引用，避免内存泄漏与碎片化。
 *
 * @return 引擎事件，缺少必要字段时返回 null
 * @author Joker.X
 */
fun AccessibilityEvent.toA11yEvent(): A11yEvent? {
    val appId = packageName ?: return null
    val name = className ?: return null
    val sourceNode = safeSource
    return A11yEvent(
        type = eventType,
        time = System.currentTimeMillis(),
        appId = appId.toString(),
        name = name.toString(),
        source = sourceNode,
    )
}
