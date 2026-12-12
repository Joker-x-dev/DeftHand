package com.joker.defthand.feature.ai.impl.model
import com.joker.defthand.feature.ai.impl.component.message


/**
 * 技能操作结果提示。
 *
 * 成功提示使用固定类型由界面映射为资源文案；失败提示保留引擎给出的具体原因，
 * 避免页面把「压缩包损坏」「内置技能冲突」等可区分问题合并成一句通用失败。
 *
 * @author Joker.X
 */
internal sealed interface AiSkillNotice {
    /** 安装成功。 */
    data object Installed : AiSkillNotice
    /** 卸载成功。 */
    data object Uninstalled : AiSkillNotice
    /**
     * 操作失败。
     *
     * @param message 失败原因
     * @author Joker.X
     */
    data class Failed(val message: String) : AiSkillNotice
}
