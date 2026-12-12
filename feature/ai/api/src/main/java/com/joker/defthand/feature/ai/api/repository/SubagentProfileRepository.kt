package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import kotlinx.coroutines.flow.StateFlow

/**
 * 子代理档案仓库契约。
 *
 * 向子代理档案页、子代理工具与子代理执行器提供唯一的档案来源：页面只订阅 [profiles] 并调用更新
 * 方法，不直接读取键值存储；工具与执行器按名称解析档案，不感知持久化格式。
 *
 * [profiles] 是内置档案与已保存自定义档案的合并结果：内置档案排在前面且定义以代码为准，
 * 用户只能启停；自定义档案按名称排列，可新增、编辑与删除。停用的档案保留在列表中但标记为未启用，
 * 不出现在派发候选中。
 *
 * 写操作按「先持久化、成功后再更新内存状态」生效，失败时保留原值，避免界面展示未持久化的档案。
 * 失败以 [Result] 返回，不向调用方抛裸异常。
 *
 * @author Joker.X
 */
interface SubagentProfileRepository {

    /**
     * 合并后的档案列表。
     *
     * 初始值为内置档案；读取完成后切换为内置档案与已保存自定义档案的合并结果。
     */
    val profiles: StateFlow<List<SubagentProfile>>

    /**
     * 新增自定义档案。
     *
     * 名称与内置档案冲突或已存在同名的自定义档案时返回失败，不做静默覆盖。
     *
     * @param profile 待保存的档案
     * @return 保存结果，成功时携带收敛后的档案
     * @author Joker.X
     */
    suspend fun addProfile(profile: SubagentProfile): Result<SubagentProfile>

    /**
     * 更新自定义档案。
     *
     * 按 [SubagentProfile.name] 定位条目；内置档案不可更新，名称不存在时返回失败。
     *
     * @param profile 待保存的档案
     * @return 保存结果
     * @author Joker.X
     */
    suspend fun updateProfile(profile: SubagentProfile): Result<Unit>

    /**
     * 删除自定义档案。
     *
     * 内置档案不可删除，名称不存在时返回失败。
     *
     * @param name 档案名
     * @return 删除结果
     * @author Joker.X
     */
    suspend fun deleteProfile(name: String): Result<Unit>

    /**
     * 启用或停用档案。
     *
     * 内置档案的启停记录在停用名单中，自定义档案直接改写条目的启用标记；名称不存在时返回失败。
     *
     * @param name 档案名
     * @param enabled 是否启用
     * @return 更新结果
     * @author Joker.X
     */
    suspend fun setProfileEnabled(name: String, enabled: Boolean): Result<Unit>

    /**
     * 重新读取持久化档案。
     *
     * 用于首次读取失败后的重试，以及外部清理存储后恢复内存状态。
     *
     * @return 读取结果，成功时携带合并后的档案列表
     * @author Joker.X
     */
    suspend fun reload(): Result<List<SubagentProfile>>
}
