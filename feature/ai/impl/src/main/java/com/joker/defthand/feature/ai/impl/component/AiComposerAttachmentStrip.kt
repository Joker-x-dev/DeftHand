package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppLazyRow
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment

/**
 * 待发送附件条。
 *
 * 横向排列附件芯片，图片、文件、文件夹与手动路径使用不同图标；每项可单独移除。
 * 芯片底色取次级容器实色，与输入区其它按钮同色，主题色只留给发送动作；
 * 两端留白让芯片避开卡片的圆角，芯片高 32dp 与 COUI 标签高度一致。
 *
 * @param attachments 待发送附件
 * @param onRemove 移除回调
 * @author Joker.X
 */
@Composable
internal fun AiComposerAttachmentStrip(
    attachments: List<AiComposerAttachment>,
    onRemove: (String) -> Unit,
) {
    AppLazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = SpaceHorizontalXSmall),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        items(attachments, key = { attachment -> attachment.id }) { attachment ->
            AppRow(
                modifier = Modifier
                    .clip(ShapeSmall)
                    .background(AppColors.secondaryContainer)
                    .padding(
                        start = SpaceHorizontalSmall,
                        end = SpacePaddingXSmall,
                        top = SpaceVerticalXSmall,
                        bottom = SpaceVerticalXSmall,
                    ),
                fillMaxWidth = false,
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
            ) {
                // 附件图标与关闭图标同取次级文字色：附件属于待发送内容，不使用主题色强调。
                CommonIcon(
                    painter = painterResource(attachmentIcon(attachment)),
                    contentDescription = attachmentDescription(attachment),
                    size = SizeIconCompact,
                    tint = AppColors.onSurfaceVariantSummary,
                )
                AppText(
                    text = attachment.displayName,
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 160.dp),
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(ShapeCircle)
                        .clickable { onRemove(attachment.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_x),
                        contentDescription = stringResource(AiRes.string.ai_composer_attach_remove),
                        size = SizeIconInline,
                        tint = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

/**
 * 附件图标。
 *
 * @param attachment 附件
 * @return 图标资源
 * @author Joker.X
 */
private fun attachmentIcon(attachment: AiComposerAttachment): Int = when (attachment) {
    is AiComposerAttachment.Image -> AiRes.drawable.ic_tabler_photo
    is AiComposerAttachment.File -> AiRes.drawable.ic_tabler_file
    is AiComposerAttachment.Folder -> AiRes.drawable.ic_tabler_folder
    is AiComposerAttachment.Path -> AiRes.drawable.ic_tabler_route
}

/**
 * 附件类型描述。
 *
 * @param attachment 附件
 * @return 无障碍描述
 * @author Joker.X
 */
@Composable
private fun attachmentDescription(attachment: AiComposerAttachment): String = stringResource(
    when (attachment) {
        is AiComposerAttachment.Image -> AiRes.string.ai_composer_attachment_image
        is AiComposerAttachment.File -> AiRes.string.ai_composer_attachment_file
        is AiComposerAttachment.Folder -> AiRes.string.ai_composer_attachment_folder
        is AiComposerAttachment.Path -> AiRes.string.ai_composer_attachment_path
    },
)

/**
 * 附件条浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiComposerAttachmentStripPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AiComposerAttachmentStrip(
                attachments = PreviewAttachments,
                onRemove = {},
            )
        }
    }
}

/** 预览用附件：覆盖图片、文件、文件夹与手动路径四种形态。 */
private val PreviewAttachments = listOf(
    AiComposerAttachment.Image(
        id = "image",
        displayName = "screenshot.png",
        dataUrl = "data:image/png;base64,",
        mimeType = "image/png",
        bytes = 24_576,
    ),
    AiComposerAttachment.File(
        id = "file",
        displayName = "notes.md",
        reference = "/sdcard/Download/notes.md",
    ),
    AiComposerAttachment.Folder(
        id = "folder",
        displayName = "Documents",
        reference = "/sdcard/Documents",
    ),
    AiComposerAttachment.Path(
        id = "path",
        displayName = "/sdcard/Download/demo.txt",
        path = "/sdcard/Download/demo.txt",
    ),
)
