package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.impl.model.AiSkillItem
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.model.AiSkillCandidateItem


/**
 * 从 GitHub 安装的技能弹层状态。
 *
 * 弹层是一个带异步步骤的流程，每个阶段对应一种可交互状态：检查中与安装中禁用入口，
 * 检查成功后可逐个选择安装，失败时展示可读原因。该状态属于弹层自身，不并入页面阶段。
 *
 * @author Joker.X
 */
internal sealed interface SkillInstallSheetState {
    /** 尚未发起检查。 */
    data object Idle : SkillInstallSheetState
    /** 正在检查仓库目录树。 */
    data object Inspecting : SkillInstallSheetState
    /**
     * 检查成功。
     *
     * @param repository 仓库标识
     * @param ref 实际使用的分支、标签或提交
     * @param items 可用技能
     * @author Joker.X
     */
    data class Candidates(
        val repository: String,
        val ref: String,
        val items: List<AiSkillCandidateItem>,
    ) : SkillInstallSheetState
    /** 正在下载并安装。 */
    data object Installing : SkillInstallSheetState
    /**
     * 检查或安装失败。
     *
     * @param message 面向用户的原因
     * @author Joker.X
     */
    data class Failed(val message: String) : SkillInstallSheetState
}
/**
 * 本地技能包导入状态。
 *
 * 导入是一次不可中断的文件事务：复制、检查、解压与落位都在同一个安装入口内完成，
 * 因此只有空闲与进行中两种状态，进行中禁用其它安装入口，避免两个事务同时改动技能目录。
 *
 * @author Joker.X
 */
internal sealed interface SkillZipImportState {
    /** 当前没有导入任务。 */
    data object Idle : SkillZipImportState
    /** 正在复制并安装所选技能包。 */
    data object Running : SkillZipImportState
}

