package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppHorizontalDivider
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.preview.AiMemoryPreviewData

/**
 * 文档卡片。
 *
 * 头部展示作用域名称与草稿用量，并可切换预览与编辑视图；正文按视图模式展示空态提示、只读文本或
 * 编辑区。文档正文不限制高度，长内容随页面滚动。
 *
 * @param entry 当前选中的作用域条目
 * @param draft 编辑草稿
 * @param draftByteSize 草稿的 UTF-8 字节数
 * @param maxByteSize 单作用域容量上限（字节）
 * @param isSaving 是否正在写入记忆
 * @param initialEditing 首次进入时的视图模式是否为编辑视图
 * @param onDraftChange 草稿变更回调
 * @author Joker.X
 */
@Composable
internal fun AiMemoryDocumentCard(
    entry: AiMemoryScopeEntry,
    draft: String,
    draftByteSize: Int,
    maxByteSize: Int,
    isSaving: Boolean,
    initialEditing: Boolean,
    onDraftChange: (String) -> Unit,
) {
    // 视图模式属于页面交互状态：切换作用域时按该作用域是否有内容重新决定。
    var editing by rememberSaveable(entry.storageKey) {
        mutableStateOf(initialEditing || entry.content.isBlank())
    }
    // 草稿超过单作用域容量上限时用量文本使用错误色。
    val overLimit = draftByteSize > maxByteSize
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppRow(
            modifier = Modifier.padding(horizontal = SpacePaddingLarge, vertical = SpacePaddingMedium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CommonIcon(
                painter = painterResource(AiRes.drawable.ic_tabler_file),
                contentDescription = null,
                tint = AppColors.primary,
            )
            SpaceHorizontalSmall()
            AppColumn(modifier = Modifier.weight(1f)) {
                AppText(
                    text = memoryScopeTitle(entry.kind, entry.label),
                    level = AppTextLevel.SECONDARY,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.onSurface,
                )
                AppText(
                    text = stringResource(
                        AiImplRes.string.ai_memory_usage,
                        formatMemoryBytes(draftByteSize),
                        formatMemoryBytes(maxByteSize),
                    ),
                    level = AppTextLevel.LABEL,
                    color = if (overLimit) AppColors.error else AppColors.onSurfaceVariantSummary,
                )
            }
            AiMemoryModeSwitch(
                editing = editing,
                enabled = !isSaving,
                onEditingChange = { editing = it },
            )
        }
        AppHorizontalDivider()
        AnimatedContent(targetState = editing, label = "memory-editor") { editMode ->
            when {
                editMode -> AiMemoryEditor(
                    value = draft,
                    enabled = !isSaving,
                    onValueChange = onDraftChange,
                )
                draft.isBlank() -> AiMemoryEmptyDocument(onStartEditing = { if (!isSaving) editing = true })
                else -> AiMemoryPreview(content = draft)
            }
        }
    }
}

/**
 * 文档卡片浅色与深色预览：只读视图与用量信息。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiMemoryDocumentCardPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AiMemoryDocumentCard(
                entry = AiMemoryPreviewData.globalEntry,
                draft = AiMemoryPreviewData.GLOBAL_CONTENT,
                draftByteSize = AiMemoryPreviewData.globalEntry.byteSize,
                maxByteSize = 64 * 1_024,
                isSaving = false,
                initialEditing = false,
                onDraftChange = {},
            )
        }
    }
}
