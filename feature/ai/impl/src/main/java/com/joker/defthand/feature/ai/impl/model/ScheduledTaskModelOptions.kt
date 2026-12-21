package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.state.ScheduledTaskModelOption

/**
 * 保留失效模型的真实标识，只有主动选择默认项才清空绑定。
 * @param modelId 草稿模型标识
 * @param unavailableLabel 失效选项文案
 * @return 包含当前选项的模型列表
 */
internal fun List<ScheduledTaskModelOption>.withCurrentModel(
    modelId: String,
    unavailableLabel: String,
): List<ScheduledTaskModelOption> = if (modelId.isBlank() || any { it.id == modelId }) {
    this
} else {
    this + ScheduledTaskModelOption(modelId, unavailableLabel)
}
