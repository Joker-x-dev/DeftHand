package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.Serializable

/**
 * 已配置的模型供应商集合与当前选中项。
 *
 * 供应商页允许为同一服务商保存多份配置（不同密钥、模型或接口地址），每份配置由
 * [AiProviderConfig.configId] 唯一标识；[selectedConfigId] 记录 Agent 运行实际读取的那一份。
 * 集合整体作为一个 JSON 文本持久化，读取与保存都经过 [normalized]，避免缺失标识、重复标识与
 * 悬空选中项进入运行期。
 *
 * 空集合是合法状态：此时没有任何用户配置，运行期回落到内置服务商的默认地址。
 *
 * @param configs 已保存的配置列表，按用户新增顺序排列
 * @param selectedConfigId 当前选中配置标识，空字符串表示未选择
 * @author Joker.X
 */
@Serializable
data class AiProviderConfigEntries(
    val configs: List<AiProviderConfig> = emptyList(),
    val selectedConfigId: String = "",
) {

    /** 当前选中的配置；选中项缺失时为 null。 */
    val selectedConfig: AiProviderConfig?
        get() = configs.firstOrNull { config -> config.configId == selectedConfigId }

    /**
     * 收敛集合取值。
     *
     * 丢弃缺失标识与重复标识的条目，条目内容按 [AiProviderConfig.normalized] 收敛；选中项缺失时
     * 回落到首项，集合为空时清空选中项。读取与写入都经过本方法，保证内存状态与持久化内容一致。
     *
     * @return 收敛后的集合
     * @author Joker.X
     */
    fun normalized(): AiProviderConfigEntries {
        val uniqueConfigs = buildList {
            val seen = mutableSetOf<String>()
            configs.forEach { config ->
                val normalized = config.normalized()
                if (normalized.configId.isEmpty() || !seen.add(normalized.configId)) return@forEach
                add(normalized)
            }
        }
        // 选中项必须指向已存在的条目，否则回落到首项。
        val resolvedSelection = selectedConfigId
            .takeIf { id -> uniqueConfigs.any { config -> config.configId == id } }
            ?: uniqueConfigs.firstOrNull()?.configId
            ?: ""
        return AiProviderConfigEntries(
            configs = uniqueConfigs,
            selectedConfigId = resolvedSelection,
        )
    }
}
