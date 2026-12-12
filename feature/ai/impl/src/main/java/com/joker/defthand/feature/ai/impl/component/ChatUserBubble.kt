package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall as VS
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall as VXS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 用户消息气泡。
 *
 * 靠右、主色底，宽度随内容自适应，上限为可用宽度的八成；下方提供回退编辑与复制两个动作。
 * 用户输入按纯文本呈现，与 Eta 的正文口径一致。
 *
 * @param text 用户输入
 * @param images 随消息发送的图片 data URL
 * @param imageSharedElementKeyPrefix 图片共享元素键前缀，与查看页按下标生成同一组键
 * @param onRewind 回退到该条消息的回调
 * @author Joker.X
 */
@Composable
internal fun UserBubble(
    text: String,
    images: List<String> = emptyList(),
    imageSharedElementKeyPrefix: String? = null,
    onRewind: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalXSmall),
    ) {
        // 气泡宽度由内容决定，上限取可用宽度的八成：短句不撑满，长句不顶到屏幕边缘。
        val bubbleMaxWidth = maxWidth * 0.8f
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
        ) {
            // 图片独立于文字气泡右对齐排布，气泡本身的配色、圆角、字体与内边距保持不变。
            if (images.isNotEmpty()) {
                UserMessageImages(
                    images = images,
                    sharedElementKeyPrefix = imageSharedElementKeyPrefix,
                )
                if (text.isNotBlank()) VS()
            }
            if (text.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .widthIn(max = bubbleMaxWidth)
                        // 参考 Google AI Edge Gallery：整圈大圆角，仅靠近发送者一侧的顶角收成直角。
                        .clip(MessageBubbleShape())
                        .background(AppColors.primary)
                        .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                ) {
                    SelectionContainer {
                        AppText(
                            text = text,
                            level = AppTextLevel.BODY,
                            color = AppColors.onPrimary,
                        )
                    }
                }
            }
            VXS()
            Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalLarge)) {
                MessageActionIcon(
                    iconRes = CoreRes.drawable.ic_tabler_pencil,
                    description = stringResource(AiRes.string.ai_chat_rewind),
                    onClick = onRewind,
                )
                MessageActionIcon(
                    iconRes = CoreRes.drawable.ic_tabler_copy,
                    description = stringResource(AiRes.string.ai_chat_copy),
                    onClick = { clipboard.setText(AnnotatedString(text)) },
                )
            }
        }
    }
}

/**
 * 用户气泡形状。
 *
 * 整圈统一圆角，靠近发送者一侧的顶角收成直角，形成指向发送者的尾巴。
 *
 * @param radius 圆角半径
 * @param hardCornerAtLeft 是否把左上角收成直角；为 false 时收右上角
 * @author Joker.X
 */
private class MessageBubbleShape(
    private val radius: Dp = RadiusExtraLarge,
    private val hardCornerAtLeft: Boolean = false,
) : Shape {

    /**
     * 生成气泡轮廓。
     *
     * @param size 绘制尺寸
     * @param layoutDirection 布局方向
     * @param density 屏幕密度
     * @return 轮廓
     * @author Joker.X
     */
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val radiusPx = with(density) { radius.toPx() }
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    topLeftCornerRadius = if (hardCornerAtLeft) CornerRadius.Zero else CornerRadius(radiusPx, radiusPx),
                    topRightCornerRadius = if (hardCornerAtLeft) CornerRadius(radiusPx, radiusPx) else CornerRadius.Zero,
                    bottomLeftCornerRadius = CornerRadius(radiusPx, radiusPx),
                    bottomRightCornerRadius = CornerRadius(radiusPx, radiusPx),
                ),
            )
        }
        return Outline.Generic(path)
    }
}

/**
 * 用户气泡浅色/深色预览。
 *
 * 分别展示纯文本与带图片两种气泡形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun UserBubblePreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background),
        ) {
            UserBubble(text = PreviewUserText, onRewind = {})
            UserBubble(
                text = PreviewUserText,
                images = listOf(PreviewUserImageDataUrl),
                onRewind = {},
            )
        }
    }
}

/** 用户气泡预览正文。 */
private const val PreviewUserText = "打开计算器输入 10086"

/** 预览用 1×1 透明 PNG 的 data URL。 */
private const val PreviewUserImageDataUrl =
    "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
