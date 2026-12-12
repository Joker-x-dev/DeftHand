package com.joker.defthand.feature.ai.api.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import com.joker.defthand.feature.ai.api.repository.CloudModelStoreRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository

/**
 * AI 模式设置。
 *
 * 云端模型改由独立数据库表存储（见 `CloudModelStoreRepository`），此处只保留选中项与运行参数；
 * 端侧模型的个性化推理参数按模型保存于独立表（见 `LocalModelConfigStoreRepository`）。
 *
 * @param selectedCloudModelId 当前选中的云端模型标识，空表示未选择
 * @param recognitionMode 识别模式
 * @param useLocalModel 是否使用端侧模型推理
 * @param selectedLocalModelId 当前选中的端侧模型标识，空表示未选择
 * @param confirmPolicy 执行确认策略索引：0 每步确认、1 仅敏感动作、2 全自动
 * @param elementLimit 单次感知最大元素数量
 * @param taskVerifyEnabled 任务结束后的完成校验开关，默认关闭；该字段存于 MMKV，不参与数据库单行表读写
 * @param pipEnabled 小窗打开开关，默认关闭；开启后任务在虚拟屏执行并通过悬浮窗展示
 * @param pipOperable 是否允许在小窗内直接操作，默认关闭；开启后点击小窗画面会注入到虚拟屏
 * @author Joker.X
 */
@Immutable
@Serializable
data class AiSettingsUiState(
    val selectedCloudModelId: String = "",
    val recognitionMode: RecognitionMode = RecognitionMode.AUTO,
    val useLocalModel: Boolean = false,
    val selectedLocalModelId: String = "",
    val confirmPolicy: Int = 1,
    val elementLimit: Int = DEFAULT_ELEMENT_LIMIT,
    val taskVerifyEnabled: Boolean = false,
    val pipEnabled: Boolean = false,
    val pipOperable: Boolean = false,
) {
    companion object {
        /** 单次感知最大元素数量默认值。 */
        const val DEFAULT_ELEMENT_LIMIT = 60

        /** 元素数量可选范围。 */
        val ELEMENT_LIMIT_RANGE = 20..120
    }
}
