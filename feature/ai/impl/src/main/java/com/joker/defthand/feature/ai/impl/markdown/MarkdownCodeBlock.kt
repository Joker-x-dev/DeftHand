package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.ai.impl.R as ImplRes
import kotlinx.coroutines.delay
import io.github.suqi8.coui.kmp.basic.IconButton

/**
 * 围栏代码块。
 *
 * 头部展示语言与复制入口，代码不折行、长行横向滚动，保留缩进与对齐。
 *
 * @param block 代码块
 * @param scope 渲染上下文
 * @author Joker.X
 */
@Composable
internal fun MarkdownCodeBlock(block: MarkdownCode, scope: MarkdownRenderScope) {
    val style = scope.style
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeMedium)
            .background(style.codeBackground)
            .border(SpaceDivider, style.subtleBorderColor, ShapeMedium),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 34.dp)
                .background(style.codeHeaderBackground)
                .padding(start = SpaceHorizontalMedium, end = SpacePaddingXSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppText(
                text = block.language ?: stringResource(ImplRes.string.ai_markdown_code_block),
                style = AppTextStyles.footnote2.copy(
                    fontFamily = if (block.language != null) FontFamily.Monospace else null,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = style.secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            MarkdownCopyButton(text = block.text.text, tint = style.secondaryColor)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SpaceDivider)
                .background(style.subtleBorderColor),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
        ) {
            MarkdownText(block, style.code, scope, softWrap = false)
        }
    }
}

/**
 * 代码块复制按钮。
 *
 * @param text 待复制的代码
 * @param tint 图标色调
 * @author Joker.X
 */
@Composable
private fun MarkdownCopyButton(text: String, tint: androidx.compose.ui.graphics.Color) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_400)
            copied = false
        }
    }
    // 图标按钮使用 minHeight 参数，AppIconButton 未暴露该能力，保留 COUI IconButton。
    IconButton(
        onClick = {
            @Suppress("DEPRECATION")
            clipboard.setText(AnnotatedString(text))
            copied = true
        },
        minWidth = 32.dp,
        minHeight = 32.dp,
    ) {
        CommonIcon(
            painter = androidx.compose.ui.res.painterResource(
                if (copied) CoreRes.drawable.ic_tabler_check else CoreRes.drawable.ic_tabler_copy,
            ),
            contentDescription = stringResource(
                if (copied) ImplRes.string.ai_markdown_copied else ImplRes.string.ai_markdown_copy_code,
            ),
            size = SizeIconInline,
            tint = if (copied) AppColors.primary else tint,
        )
    }
}
