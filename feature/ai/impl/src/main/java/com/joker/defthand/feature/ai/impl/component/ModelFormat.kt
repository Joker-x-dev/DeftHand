package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.api.model.CloudModel
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 模型状态行文本：体积，并按模型能力追加能力标识。
 *
 * @param sizeBytes 文件字节数
 * @param supportVision 是否支持图片
 * @param supportThinking 是否支持思考过程
 * @param supportAgent 是否支持 Agent 工具调用
 * @return 展示文本
 * @author Joker.X
 */
@Composable
fun modelStatusText(
    sizeBytes: Long,
    supportVision: Boolean,
    supportThinking: Boolean = false,
    supportAgent: Boolean = false,
): String {
    val parts = buildList {
        add(formatModelSize(sizeBytes))
        if (supportVision) add(stringResource(AiRes.string.ai_model_support_vision))
        if (supportThinking) add(stringResource(AiRes.string.ai_model_support_thinking))
        if (supportAgent) add(stringResource(AiRes.string.ai_model_support_agent))
    }
    return parts.joinToString(" · ")
}

/**
 * 云端模型卡片说明行：接口格式，支持图片输入时追加视觉能力。
 *
 * 上下文长度、最大输出等推理参数在编辑弹层内查看，卡片只保留接口身份。
 *
 * @param model 云端模型配置
 * @return 展示文本
 * @author Joker.X
 */
@Composable
fun cloudModelSummary(model: CloudModel): String {
    val formatLabel = stringResource(
        when (model.format) {
            CloudModel.FORMAT_ANTHROPIC -> AiRes.string.ai_cloud_format_anthropic
            CloudModel.FORMAT_GEMINI -> AiRes.string.ai_cloud_format_gemini
            else -> AiRes.string.ai_cloud_format_openai
        }
    )
    return if (model.supportVision) {
        "$formatLabel · ${stringResource(AiRes.string.ai_model_support_vision)}"
    } else {
        formatLabel
    }
}

/**
 * 字节数格式化为可读大小。
 *
 * @param bytes 字节数
 * @return 形如 `2.4 GB` 或 `289 MB` 的文本
 * @author Joker.X
 */
fun formatModelSize(bytes: Long): String {
    val mb = bytes / 1024.0 / 1024.0
    return if (mb >= 1024.0) {
        "${kotlin.math.round(mb / 1024.0 * 10) / 10} GB"
    } else {
        "${kotlin.math.round(mb).toInt()} MB"
    }
}
