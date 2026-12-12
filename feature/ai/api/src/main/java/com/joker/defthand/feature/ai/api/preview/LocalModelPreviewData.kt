package com.joker.defthand.feature.ai.api.preview

import androidx.compose.runtime.Immutable
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.core.base.state.BaseDbListUiState

/**
 * 端侧模型列表预览数据。
 *
 * 已下载列表与导入列表是同一个页面上的两段内容，且都受 [BaseDbListUiState] 驱动，
 * 因此以一份组合输入同时给出状态与两段列表，覆盖有数据、仅导入与空列表三种情形。
 * 会话页的「已下载模型」也复用这里的列表，避免同一份模型数据写两遍。
 *
 * @author Joker.X
 */

/** 已下载模型样本，覆盖支持视觉与纯文本两种能力。 */
val previewDownloadedModels: List<LocalModel> = listOf(
    LocalModel(
        id = "Gemma-4-E2B-it",
        displayName = "Gemma 4 E2B",
        modelId = "litert-community/gemma-4-E2B-it-litert-lm",
        fileName = "gemma-4-E2B-it.litertlm",
        commitHash = "preview",
        sizeBytes = 2_576_980_378L,
        minRamGb = 4,
        supportVision = true,
        description = "支持图文输入，32K 上下文，综合能力好。",
    ),
    LocalModel(
        id = "Qwen2.5-1.5B-Instruct",
        displayName = "Qwen2.5 1.5B",
        modelId = "litert-community/Qwen2.5-1.5B-Instruct",
        fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        commitHash = "preview",
        sizeBytes = 1_597_931_520L,
        minRamGb = 6,
        supportVision = false,
        description = "通义千问 1.5B，中文表现较好。",
    ),
)

/** 从本地文件导入的模型样本。 */
val previewImportedModels: List<LocalModel> = listOf(
    LocalModel(
        id = "imported.litertlm",
        displayName = "gemma-4-E2B-it.litertlm",
        modelId = "",
        fileName = "gemma-4-E2B-it.litertlm",
        commitHash = "",
        sizeBytes = 2_790_536_000L,
        minRamGb = 0,
        supportVision = false,
        description = "从本地文件导入的模型。",
        imported = true,
    ),
)

/**
 * 端侧模型列表预览输入。
 *
 * @param uiState 列表状态，用于驱动加载、成功、空态与错误分支
 * @param downloaded 已下载模型
 * @param imported 本地导入模型
 * @author Joker.X
 */
@Immutable
data class LocalModelListPreviewState(
    val uiState: BaseDbListUiState = BaseDbListUiState.Success,
    val downloaded: List<LocalModel> = emptyList(),
    val imported: List<LocalModel> = emptyList(),
)

/**
 * 端侧模型列表预览参数提供者。
 *
 * 覆盖两段列表均有数据、仅有导入模型与空列表三种输入，
 * 其中的空列表输入同时驱动页面的空态分支。
 *
 * @author Joker.X
 */
class LocalModelListPreviewStateParameterProvider :
    PreviewParameterProvider<LocalModelListPreviewState> {

    /** 有数据、仅导入与空列表三组稳定输入。 */
    override val values: Sequence<LocalModelListPreviewState>
        get() = sequenceOf(
            LocalModelListPreviewState(
                downloaded = previewDownloadedModels,
                imported = previewImportedModels,
            ),
            LocalModelListPreviewState(imported = previewImportedModels),
            LocalModelListPreviewState(
                uiState = BaseDbListUiState.Empty,
                downloaded = emptyList(),
                imported = emptyList(),
            ),
        )
}
