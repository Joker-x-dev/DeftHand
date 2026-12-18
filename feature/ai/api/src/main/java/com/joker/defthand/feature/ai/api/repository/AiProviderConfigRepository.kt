package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import kotlinx.coroutines.flow.StateFlow

/**
 * 模型供应商配置仓库契约。
 *
 * 向模型供应商页、Agent 运行入口与端侧模型入口提供唯一配置来源：页面只订阅 [configs] 与
 * [selectedConfigId] 并调用更新方法，不直接读取键值存储，也不自行拼装运行期模型配置（由配置模型
 * 的转换扩展完成）。
 *
 * 仓库同时维护多条配置与当前选中项：同一服务商可以保存多份不同密钥、模型或接口地址的配置，
 * 只有选中项会作为 [config] 进入 Agent 运行。新增、更新、删除与切换选中都以「先持久化、成功后再
 * 更新内存状态」的方式生效，失败时保留原值。
 *
 * 失败以 `kotlin.Result` 返回，与 core 层一次性操作的处理方式一致；仓库不向调用方抛裸异常。
 *
 * @author Joker.X
 */
interface AiProviderConfigRepository {

    /**
     * 已保存的配置列表。
     *
     * 初始值为空集合；读取完成后切换为已保存内容，未保存过配置时保持空集合。
     */
    val configs: StateFlow<List<AiProviderConfig>>

    /**
     * 当前选中配置标识。
     *
     * 空字符串表示没有任何配置；集合非空时始终指向其中一个配置。
     */
    val selectedConfigId: StateFlow<String>

    /**
     * 当前选中的配置。
     *
     * 没有任何配置时为 null，页面据此展示未配置状态。
     */
    val selectedConfig: StateFlow<AiProviderConfig?>

    /**
     * 运行期使用的模型配置。
     *
     * 取当前选中项；没有任何用户配置时回落到内置服务商目录首项的默认值，使 Agent 运行入口在
     * 首次使用阶段仍有可解析的接口地址。
     */
    val config: StateFlow<AiProviderConfig>

    /**
     * 新增配置并选中它。
     *
     * 配置标识为空时由仓库分配；标识已存在时按更新处理，不产生重复条目。
     *
     * @param config 待保存的配置
     * @return 保存结果，成功时携带分配标识后的配置
     * @author Joker.X
     */
    suspend fun addConfig(config: AiProviderConfig): Result<AiProviderConfig>

    /**
     * 更新已保存的配置。
     *
     * 按 [AiProviderConfig.configId] 定位条目，标识不存在时按新增处理。
     *
     * @param config 待保存的配置
     * @return 保存结果
     * @author Joker.X
     */
    suspend fun updateConfig(config: AiProviderConfig): Result<Unit>

    /**
     * 删除配置。
     *
     * 删除选中项时选中最接近的一条配置，集合变空时清空选中项。
     *
     * @param configId 配置标识
     * @return 删除结果
     * @author Joker.X
     */
    suspend fun deleteConfig(configId: String): Result<Unit>

    /**
     * 切换当前选中配置。
     *
     * 标识不存在时不改变任何状态，返回失败。
     *
     * @param configId 目标配置标识
     * @return 切换结果
     * @author Joker.X
     */
    suspend fun selectConfig(configId: String): Result<Unit>

    /**
     * 清除已保存的全部配置。
     *
     * 清空后 [configs] 为空集合，[config] 回落到内置服务商目录首项的默认值。
     *
     * @return 清除结果
     * @author Joker.X
     */
    suspend fun restoreDefault(): Result<Unit>

    /**
     * 重新读取持久化配置。
     *
     * 用于首次读取失败后的重试，以及外部清理存储后恢复内存状态。
     *
     * @return 读取结果，成功时携带读取到的配置列表
     * @author Joker.X
     */
    suspend fun reload(): Result<List<AiProviderConfig>>

    /**
     * 保存或更新单个模型条目。
     *
     * 按模型条目标识定位，不存在时追加；更新当前选中模型标识与旧版单模型字段，保证运行期一致。
     *
     * @param configId 供应商配置标识
     * @param model 模型条目
     * @param select 是否同时设为当前模型
     * @return 保存结果
     */
    suspend fun saveModel(configId: String, model: ProviderModel, select: Boolean = false): Result<Unit>

    /**
     * 删除单个模型条目。
     *
     * @param configId 供应商配置标识
     * @param modelKey 模型条目标识
     * @return 删除结果
     */
    suspend fun deleteModel(configId: String, modelKey: String): Result<Unit>

    /**
     * 批量导入模型条目。
     *
     * @param configId 供应商配置标识
     * @param models 待导入模型，已存在的同模型标识条目更新元数据并保留用户覆写
     * @param selectFirst 是否将首个导入条目设为当前模型
     * @return 新增与更新后的模型数量
     */
    suspend fun importModels(configId: String, models: List<ProviderModel>, selectFirst: Boolean = false): Result<Int>

    /**
     * 切换当前模型条目。
     *
     * @param configId 供应商配置标识
     * @param modelKey 模型条目标识
     * @return 切换结果
     */
    suspend fun selectModel(configId: String, modelKey: String): Result<Unit>

    /**
     * 切换模型启用状态。
     *
     * @param configId 供应商配置标识
     * @param modelKey 模型条目标识
     * @param enabled 是否启用
     * @return 更新结果
     */
    suspend fun setModelEnabled(configId: String, modelKey: String, enabled: Boolean): Result<Unit>
}