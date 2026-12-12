package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.component.providerName

/**
 * 模型供应商配置的展示名称。
 *
 * 优先使用配置名称（用户可以重命名），未命名时回落到模型标识，仍未填写时使用调用方提供的兜底文案；
 * 输入栏模型菜单与供应商列表共用同一套命名规则。
 *
 * @param fallback 名称与模型标识都为空时使用的文案
 * @return 展示名称
 * @author Joker.X
 */
internal fun AiProviderConfig.configDisplayName(fallback: String): String =
    providerName.ifBlank { model.ifBlank { fallback } }

/**
 * 输入栏模型标签的展示文本。
 *
 * 依次尝试端侧模型名、当前选中供应商配置的名称、可用的端侧模型名，最后回落未配置文案：
 *
 * 1. 端侧模式且已选端侧模型时展示端侧模型名；
 * 2. 选中的供应商配置优先于空悬的端侧模式，避免配置完成后标签仍显示未配置；
 * 3. 端侧模式未选中供应商配置时仍展示已选端侧模型；
 * 4. 都没有时展示未配置文案，提示用户先去模型页配置。
 *
 * @param useLocalModel 当前是否使用端侧模型
 * @param localModelName 当前端侧模型展示名
 * @param providerConfig 当前选中的供应商配置，未选择时为 null
 * @param unconfiguredText 未配置任何模型时使用的文案
 * @return 模型标签文本
 * @author Joker.X
 */
internal fun composerModelLabel(
    useLocalModel: Boolean,
    localModelName: String?,
    providerConfig: AiProviderConfig?,
    unconfiguredText: String,
): String {
    val usableLocalName = localModelName?.takeIf { it.isNotBlank() }
    if (useLocalModel && usableLocalName != null) return usableLocalName
    if (providerConfig != null) return providerConfig.configDisplayName(unconfiguredText)
    return usableLocalName ?: unconfiguredText
}
