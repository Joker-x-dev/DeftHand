package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend

/** 本地模型导入草稿，兼容加速器至少保留一项。
 * @property name 可选显示名称
 * @property config 推理参数
 * @property supportVision 图片支持
 * @property speculativeDecoding 投机解码能力
 * @property accelerators 兼容加速器
 */
internal data class LocalModelImportDraft(
    val name: String,
    val config: LocalModelConfig = LocalModelConfig(),
    val supportVision: Boolean = false,
    val speculativeDecoding: Boolean = false,
    val accelerators: Set<ModelBackend> = setOf(ModelBackend.GPU),
) {
    /**
     * @param backend 目标后端
     * @param selected 是否选中
     * @return 至少包含一个加速器的草稿
     */
    fun select(backend: ModelBackend, selected: Boolean): LocalModelImportDraft {
        val next = if (selected) accelerators + backend else accelerators - backend
        return copy(accelerators = next.ifEmpty { setOf(backend) })
    }
}
