package com.joker.defthand.feature.ai.impl.runtime.inference

import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.google.ai.edge.litertlm.Backend
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.runtime.local.LocalLlmEngine
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.api.model.ModelCapabilities
import com.joker.defthand.feature.ai.api.repository.CloudModelStoreRepository
import javax.inject.Inject
import javax.inject.Singleton
import com.joker.defthand.feature.ai.api.runtime.AiInferenceEngine
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 推理引擎提供者。
 *
 * 按设置返回当前生效的引擎：启用端侧模型且模型已下载时返回本地引擎，否则返回云端引擎；
 * 模型能力随所选来源变化，用于决定是否发送截图等视觉信息。
 *
 * @param remoteLlmEngine 云端推理引擎
 * @param localLlmEngine 端侧推理引擎
 * @param settingsState AI 设置状态
 * @param localModelRepository 端侧模型仓库
 * @param cloudModelStoreRepository 云端模型仓库
 * @author Joker.X
 */
@Singleton
internal class AiEngineProviderImpl @Inject constructor(
    private val remoteLlmEngine: RemoteLlmEngine,
    private val localLlmEngine: LocalLlmEngine,
    private val settingsState: AiSettingsState,
    private val localModelRepository: LocalModelRepository,
    private val cloudModelStoreRepository: CloudModelStoreRepository,
) : AiEngineProvider {

    /**
     * 返回当前生效的推理引擎。
     *
     * @return 推理引擎
     * @author Joker.X
     */
    override fun current(): AiInferenceEngine = if (isLocalActive()) localLlmEngine else remoteLlmEngine

    /**
     * 返回当前模型的能力声明。
     *
     * 端侧模型按所选模型的信息声明视觉能力；云端模型按多模态处理。
     *
     * @return 模型能力
     * @author Joker.X
     */
    override fun capabilities(): ModelCapabilities {
        if (isLocalActive()) {
            // 端侧图像识别只在 GPU 后端可用，引擎已固定 GPU 优先并在支持时启用视觉编码器。
            val model = activeLocalModel()
            return ModelCapabilities(
                text = true,
                vision = model?.supportVision == true,
                toolCalling = false,
                jsonOutput = true,
                isLocal = true,
            )
        }
        return ModelCapabilities(
            text = true,
            // 云端模型按自身声明的图片能力决定，未选择或未声明时不支持视觉。
            vision = activeCloudModel()?.supportVision == true,
            toolCalling = false,
            jsonOutput = true,
            isLocal = false,
        )
    }

    /**
     * 当前是否使用端侧模型。
     *
     * @return 使用端侧模型时为 true
     * @author Joker.X
     */
    override fun isLocalActive(): Boolean {
        val settings = settingsState.uiState.value
        if (!settings.useLocalModel) return false
        val model = activeLocalModel() ?: return false
        return localModelRepository.isInstalled(model)
    }

    /**
     * 当前选中的端侧模型。
     *
     * @return 模型，未选择时为 null
     * @author Joker.X
     */
    override fun activeLocalModel() = settingsState.uiState.value.selectedLocalModelId
        .takeIf { it.isNotBlank() }
        ?.let { localModelRepository.find(it) }

    /**
     * 当前选中的云端模型。
     *
     * @return 模型，未选择时为 null
     * @author Joker.X
     */
    private fun activeCloudModel() = settingsState.uiState.value.selectedCloudModelId
        .takeIf { it.isNotBlank() }
        ?.let { cloudModelStoreRepository.activeModel(it) }
}