package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 动作执行接口的公共类型。
 *
 * 供聚合器、工具执行器与生产实现共用，使执行器只依赖这些纯数据描述，不直接接触 Android API。
 *
 * @author Joker.X
 */

/**
 * 文本写入方式。
 *
 * 取值与 type_text 的 mode 枚举一致。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentTextMode {

    /** 整体替换输入框内容。 */
    @SerialName("replace")
    REPLACE,

    /** 在光标处追加。 */
    @SerialName("append")
    APPEND,
}

/**
 * 文本写入结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentTextInputResult {

    /**
     * 文本已写入。
     *
     * @param verified 读回校验是否通过
     * @author Joker.X
     */
    data class Applied(val verified: Boolean) : AgentTextInputResult

    /** 没有可写入的输入框。 */
    data object NoTarget : AgentTextInputResult

    /** 输入框拒绝写入。 */
    data object Rejected : AgentTextInputResult

    /** 无障碍通道不可用。 */
    data object Unavailable : AgentTextInputResult
}

/**
 * 可下发的系统全局动作。
 *
 * @author Joker.X
 */
internal enum class AgentGlobalAction {

    /** 返回。 */
    BACK,

    /** 回到桌面。 */
    HOME,

    /** 打开最近任务。 */
    RECENTS,

    /** 下拉通知栏。 */
    NOTIFICATIONS,

    /** 展开快捷设置。 */
    QUICK_SETTINGS,
}

/**
 * 目标包名的窗口可见性。
 *
 * @author Joker.X
 */
internal enum class AgentPackageVisibility {

    /** 目标包名存在可读窗口。 */
    VISIBLE,

    /** 全部可读窗口都不属于目标包名。 */
    GONE,

    /** 查询未完成或存在归属未知的前景窗口。 */
    UNKNOWN,
}

/**
 * 剪贴板读取结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentClipboardRead {

    /**
     * 读取到文本。
     *
     * @param value 剪贴板文本
     * @author Joker.X
     */
    data class Text(val value: String) : AgentClipboardRead

    /** 剪贴板为空。 */
    data object Empty : AgentClipboardRead

    /** 剪贴板不可读。 */
    data object Unavailable : AgentClipboardRead
}

/**
 * 粘贴剪贴板结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentClipboardPaste {

    /**
     * 已粘贴。
     *
     * @param characters 粘贴字符数
     * @author Joker.X
     */
    data class Pasted(val characters: Int) : AgentClipboardPaste

    /** 剪贴板为空。 */
    data object Empty : AgentClipboardPaste

    /** 剪贴板不可读或写入被拒绝。 */
    data object Unavailable : AgentClipboardPaste

    /** 没有可写入的输入框。 */
    data object NoTarget : AgentClipboardPaste
}
