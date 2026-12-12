package com.joker.defthand.feature.ai.api.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.ai.api.model.AiIslandCameraPosition
import com.joker.defthand.feature.ai.api.model.AiIslandConfig
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend

/**
 * AI 设置页预览数据。
 *
 * 灵动岛设置页与端侧模型调参弹层都以「配置对象」为输入，默认配置无法覆盖非默认外观
 * 与开启高级推理选项后的布局，因此在此提供一组已调整的配置。
 *
 * @author Joker.X
 */

/** 已调整尺寸、挖孔位置与偏移的灵动岛配置。 */
val previewIslandConfig: AiIslandConfig = AiIslandConfig(
    cameraPosition = AiIslandCameraPosition.LEFT,
    offsetXDp = -24,
    offsetYDp = 18,
    widthDp = 220,
    cameraGapDp = 32,
    heightDp = 44,
    cornerDp = 22,
)

/** 已开启投机解码与节点识别的端侧模型配置。 */
val previewLocalModelConfigTuned: LocalModelConfig = LocalModelConfig(
    backend = ModelBackend.CPU,
    maxNumTokens = 2048,
    topK = 40,
    topP = 0.9f,
    temperature = 0.7f,
    enableSpeculativeDecoding = true,
    recognitionMode = RecognitionMode.NODE,
)

/** 全部使用默认值的端侧模型配置。 */
val previewLocalModelConfigDefault: LocalModelConfig = LocalModelConfig()

/**
 * 端侧模型配置预览参数提供者。
 *
 * @author Joker.X
 */
class LocalModelConfigPreviewParameterProvider : PreviewParameterProvider<LocalModelConfig> {

    /** 已调整与默认两组稳定输入。 */
    override val values: Sequence<LocalModelConfig>
        get() = sequenceOf(
            previewLocalModelConfigTuned,
            previewLocalModelConfigDefault,
        )
}
