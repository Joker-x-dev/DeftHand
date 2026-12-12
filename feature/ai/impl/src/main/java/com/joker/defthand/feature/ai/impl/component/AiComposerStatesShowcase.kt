package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXLarge
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.model.AiComposerStats
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewComposerContract
import com.joker.defthand.feature.ai.impl.preview.previewComposerInputActions
import com.joker.defthand.feature.ai.impl.preview.previewComposerInputState
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage

/** 陈列中使用的多行输入文本。 */
private const val ShowcaseMultilineTask =
    "每天早上9点帮我推送AI行业动态，另外把昨天的科技新闻整理成三条摘要，按重要程度排序"

/** 陈列中使用的单行输入文本。 */
private const val ShowcaseTask = "每天早上9点帮我推送AI行业动态"

/** 陈列中使用的识别文本。 */
private const val ShowcaseRecognitionText = "帮我打开抖音搜索原神"

/** 陈列用的上下文用量：接近上下文窗口上限，用于展示圆环进度。 */
private val ShowcaseStats = AiComposerStats(
    usage = AgentRunUsage(contextTokens = 86_400, steps = 6, requestCount = 6),
    contextWindow = 128_000,
)

/** 陈列用的待发送附件。 */
private val ShowcaseAttachments = listOf(
    AiComposerAttachment.Image(
        id = "showcase-image",
        displayName = "screenshot.png",
        dataUrl = "data:image/png;base64,",
        mimeType = "image/png",
        bytes = 24_576,
    ),
    AiComposerAttachment.File(
        id = "showcase-file",
        displayName = "notes.md",
        reference = "/sdcard/Download/notes.md",
    ),
)

/**
 * 输入区全部形态的静态陈列。
 *
 * 供 Demo 页面在真机上逐形态对照调参：每个形态上方带中文小标题，
 * 只使用预览契约与静态数据，不接入 ViewModel、网络与真实交互。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AiComposerStatesShowcase(modifier: Modifier = Modifier) {
    val contract: AiComposerContract = remember { AiChatPreviewComposerContract() }
    AppColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalXLarge),
    ) {
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_collapsed_empty)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(),
                inputActions = previewComposerInputActions(),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_collapsed_text)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(task = ShowcaseTask, active = false),
                inputActions = previewComposerInputActions(),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_expanded_empty)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(active = true),
                inputActions = previewComposerInputActions(),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_expanded_text)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(task = ShowcaseTask, active = true),
                inputActions = previewComposerInputActions(),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_recording)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(recording = true)
                    .copy(recognitionText = ShowcaseRecognitionText),
                inputActions = previewComposerInputActions(),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_running)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(active = true),
                inputActions = previewComposerInputActions(),
                runControls = AiRunControls(phase = AgentRunPhase.RUNNING),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_attachments)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(attachments = ShowcaseAttachments),
                inputActions = previewComposerInputActions(),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_multiline)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(task = ShowcaseMultilineTask, active = true),
                inputActions = previewComposerInputActions(),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_voice_disabled)) {
            AiComposerContent(
                contract = contract,
                inputState = previewComposerInputState(voiceEnabled = false),
                inputActions = previewComposerInputActions(),
            )
        }
        ComposerStateSection(title = stringResource(ImplRes.string.ai_composer_state_buttons)) {
            ComposerButtonsRow(contract = contract)
        }
    }
}

/**
 * 上下文按钮与模型选择器的独立行。
 *
 * 两个入口渲染在同一个实底卡片中，便于对照尺寸、间距与底色；
 * 排布与展开态一致：上下文圆环在左侧且不铺底色，模型选择在行尾。
 *
 * @param contract 输入胶囊契约
 * @author Joker.X
 */
@Composable
private fun ComposerButtonsRow(contract: AiComposerContract) {
    ComposerCardSurface(expanded = true) {
        AppRow(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AiContextUsageButton(stats = ShowcaseStats)
            // 弹性占位把模型选择推到行尾，与展开态工具行的排布一致。
            Spacer(modifier = Modifier.weight(1f))
            AiComposerModelMenu(
                contract = contract,
                expanded = false,
                onExpandedChange = {},
            )
        }
    }
}

/**
 * 陈列中的单个形态区块：中文小标题加形态内容。
 *
 * @param title 形态名称
 * @param content 形态内容
 * @author Joker.X
 */
@Composable
private fun ComposerStateSection(
    title: String,
    content: @Composable () -> Unit,
) {
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
        AppText(
            text = title,
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
            modifier = Modifier.padding(start = SpaceHorizontalMedium),
        )
        content()
    }
}
