package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.AiStepEvent
import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity

/**
 * 步骤记录转执行事件。
 *
 * 步骤表保留了执行时的目标信息（来源、归一化坐标、选择器、输入文本），
 * 转换录制与规则都依赖这些字段，因此历史步骤必须能还原成事件而不是只看展示文本。
 *
 * @return 执行事件
 * @author Joker.X
 */
fun AiStepEntity.toStepEvent(): AiStepEvent = AiStepEvent(
    step = step,
    planIndex = planIndex,
    foregroundPackage = foregroundPackage,
    elementCount = elementCount,
    modelOutput = modelOutput,
    actionDescription = action,
    result = result,
    success = success,
    source = source,
    startX = startX,
    startY = startY,
    endX = endX,
    endY = endY,
    selector = selector,
    inputText = inputText,
    settleMs = settleMs,
)
