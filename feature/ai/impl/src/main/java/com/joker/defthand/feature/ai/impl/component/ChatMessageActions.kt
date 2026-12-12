package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.model.AiRunStats
import kotlinx.coroutines.delay

/** 复制成功反馈时长（毫秒）。 */
private const val COPY_FEEDBACK_MILLIS = 1_400L

/**
 * 消息操作图标。
 *
 * 图标保持中性色、无底色，可点热区由内边距补足；按压时给出水波纹反馈。
 *
 * @param iconRes 图标资源
 * @param description 无障碍描述
 * @param onClick 点击回调
 * @param enabled 是否可用
 * @param tint 覆盖色调，为空时使用中性色
 * @author Joker.X
 */
@Composable
internal fun MessageActionIcon(
    iconRes: Int,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color? = null,
) {
    Box(
        modifier = Modifier
            .clip(ShapeSmall)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(SpacePaddingXSmall),
        contentAlignment = Alignment.Center,
    ) {
        CommonIcon(
            painter = painterResource(iconRes),
            contentDescription = description,
            size = SizeIconAction,
            tint = when {
                !enabled -> AppColors.disabledOnSurface
                tint != null -> tint
                else -> AppColors.onSurfaceVariantSummary
            },
        )
    }
}

/**
 * 助手回复下方的操作行。
 *
 * 顺序与 Eta 一致：复制、朗读、重新生成、删除、分支，末尾是本轮统计胶囊。复制后短暂显示
 * 对勾反馈；统计胶囊只在有可展示数据时出现。
 *
 * @param ttsEnabled 是否显示朗读入口
 * @param ttsSpeaking 是否正在朗读本条回复
 * @param onSpeak 朗读回调
 * @param copyText 待复制的正文
 * @param onRegenerate 重新生成回调
 * @param onDelete 删除本轮回调
 * @param onBranch 创建分支回调
 * @param stats 本轮运行统计，为空或没有实测耗时时不显示统计胶囊
 * @param sessionTurns 会话累计轮数
 * @param sessionSteps 会话累计步数
 * @param actionsEnabled 操作是否可用
 * @author Joker.X
 */
@Composable
internal fun ChatAssistantActionRow(
    ttsEnabled: Boolean,
    ttsSpeaking: Boolean,
    onSpeak: () -> Unit,
    copyText: String,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit,
    onBranch: () -> Unit,
    stats: AiRunStats?,
    sessionTurns: Int,
    sessionSteps: Int,
    actionsEnabled: Boolean = true,
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPY_FEEDBACK_MILLIS)
            copied = false
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
    ) {
        MessageActionIcon(
            iconRes = if (copied) CoreRes.drawable.ic_tabler_check else CoreRes.drawable.ic_tabler_copy,
            description = stringResource(
                if (copied) ImplRes.string.ai_chat_copied else ImplRes.string.ai_chat_copy_answer,
            ),
            enabled = actionsEnabled,
            tint = if (copied) AppColors.primary else null,
            onClick = {
                @Suppress("DEPRECATION")
                clipboard.setText(AnnotatedString(copyText))
                copied = true
            },
        )
        // 设备没有系统朗读引擎时不显示喇叭，避免点了没反应。
        if (ttsEnabled) {
            AiTtsSpeakerButton(speaking = ttsSpeaking, onClick = onSpeak)
        }
        MessageActionIcon(
            iconRes = ImplRes.drawable.ic_tabler_refresh,
            description = stringResource(ImplRes.string.ai_chat_regenerate),
            enabled = actionsEnabled,
            onClick = onRegenerate,
        )
        MessageActionIcon(
            iconRes = CoreRes.drawable.ic_tabler_trash,
            description = stringResource(ImplRes.string.ai_chat_delete_turn),
            enabled = actionsEnabled,
            onClick = onDelete,
        )
        MessageActionIcon(
            iconRes = ImplRes.drawable.ic_tabler_arrows_split_2,
            description = stringResource(ImplRes.string.ai_chat_branch),
            enabled = actionsEnabled,
            onClick = onBranch,
        )
        // 有实测耗时即显示胶囊，Token 是否上报只影响弹层里的明细行。
        if (shouldShowTurnStatsCapsule(stats) && stats != null) {
            AiTurnStatsPill(
                stats = stats,
                sessionTurns = sessionTurns,
                sessionSteps = sessionSteps,
            )
        }
    }
}

/**
 * 消息操作栏浅色/深色预览。
 *
 * 覆盖朗读入口、复制反馈、统计胶囊与图标按钮的可用、禁用两种外观。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ChatMessageActionsPreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(vertical = SpaceVerticalSmall),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            ChatAssistantActionRow(
                ttsEnabled = true,
                ttsSpeaking = false,
                onSpeak = {},
                copyText = PreviewCopyText,
                onRegenerate = {},
                onDelete = {},
                onBranch = {},
                stats = PreviewActionStats,
                sessionTurns = 1,
                sessionSteps = 2,
            )
            Row(
                modifier = Modifier.padding(horizontal = SpaceHorizontalXSmall),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
            ) {
                MessageActionIcon(
                    iconRes = CoreRes.drawable.ic_tabler_arrow_down,
                    description = "可用状态",
                    onClick = {},
                )
                MessageActionIcon(
                    iconRes = CoreRes.drawable.ic_tabler_arrow_down,
                    description = "禁用状态",
                    onClick = {},
                    enabled = false,
                )
            }
        }
    }
}

/** 操作栏预览用正文。 */
private const val PreviewCopyText = "已打开计算器并输入 10086。"

/** 操作栏预览用统计。 */
private val PreviewActionStats = AiRunStats(
    llmMs = 7_800L,
    toolMs = 1_200L,
    inputTokens = 12_400L,
    outputTokens = 680L,
    requestCount = 3,
)