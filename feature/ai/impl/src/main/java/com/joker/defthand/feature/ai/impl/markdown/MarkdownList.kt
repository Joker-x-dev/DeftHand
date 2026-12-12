package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.ai.impl.R as ImplRes

/**
 * 计算列表标记占用的宽度。
 *
 * @param block 列表
 * @return 标记槽位宽度
 * @author Joker.X
 */
private fun listMarkerWidth(block: MarkdownList): Dp = if (block.ordered) {
    val digits = (block.items.lastOrNull()?.number ?: 1).toString().length
    // 单位数序号贴齐正文左边界，多位数按最长序号预留槽位，保证列表项正文左边缘统一。
    if (digits <= 1) 18.dp else (digits * 9 + 6).dp
} else {
    14.dp
}

/**
 * 判断列表项是否包含结构化内容。
 *
 * @return 多块或非段落内容时为 true
 * @author Joker.X
 */
private fun MarkdownListItem.hasStructuredContent(): Boolean =
    blocks.size > 1 || blocks.any { it !is MarkdownParagraph }

/**
 * 计算相邻列表项之间的间距。
 *
 * @param previous 前一项
 * @param current 当前项
 * @param loose 是否松散列表
 * @param answer 是否回答语气
 * @return 项间距
 * @author Joker.X
 */
private fun listItemGap(
    previous: MarkdownListItem,
    current: MarkdownListItem,
    loose: Boolean,
    answer: Boolean,
): Dp = when {
    loose -> if (answer) 11.dp else 8.dp
    previous.hasStructuredContent() || current.hasStructuredContent() -> if (answer) 10.dp else 7.dp
    else -> if (answer) 6.dp else 4.dp
}

/**
 * 列表块。
 *
 * @param block 列表
 * @param scope 渲染上下文
 * @author Joker.X
 */
@Composable
internal fun MarkdownListBlock(block: MarkdownList, scope: MarkdownRenderScope) {
    val depth = LocalListDepth.current
    val answer = scope.style.tone == MarkdownTone.Answer
    val markerWidth = listMarkerWidth(block)
    Column(Modifier.fillMaxWidth()) {
        block.items.forEachIndexed { index, item ->
            key(item.offset) {
                val previous = block.items.getOrNull(index - 1)
                if (previous != null) {
                    Spacer(Modifier.height(listItemGap(previous, item, block.loose, answer)))
                }
                MarkdownListItemRow(
                    item = item,
                    ordered = block.ordered,
                    loose = block.loose,
                    depth = depth,
                    markerWidth = markerWidth,
                    scope = scope,
                )
            }
        }
    }
}

/**
 * 单个列表项。
 *
 * @param item 列表项
 * @param ordered 是否为有序列表
 * @param loose 是否松散列表
 * @param depth 嵌套层级
 * @param markerWidth 标记槽位宽度
 * @param scope 渲染上下文
 * @author Joker.X
 */
@Composable
private fun MarkdownListItemRow(
    item: MarkdownListItem,
    ordered: Boolean,
    loose: Boolean,
    depth: Int,
    markerWidth: Dp,
    scope: MarkdownRenderScope,
) {
    val useBaselineAlignment = ordered && item.checked == null
    Row(Modifier.fillMaxWidth()) {
        ListMarker(item = item, ordered = ordered, depth = depth, width = markerWidth, scope = scope)
        CompositionLocalProvider(LocalListDepth provides depth + 1) {
            MarkdownBlockColumn(
                blocks = item.blocks,
                scope = scope,
                compact = !loose,
                modifier = Modifier
                    .weight(1f)
                    .then(if (useBaselineAlignment) Modifier.alignByBaseline() else Modifier),
            )
        }
    }
}

/**
 * 列表项标记。
 *
 * @param item 列表项
 * @param ordered 是否为有序列表
 * @param depth 嵌套层级
 * @param width 标记槽位宽度
 * @param scope 渲染上下文
 * @author Joker.X
 */
@Composable
private fun RowScope.ListMarker(
    item: MarkdownListItem,
    ordered: Boolean,
    depth: Int,
    width: Dp,
    scope: MarkdownRenderScope,
) {
    val style = scope.style
    val reveal = scope.reveal
    val firstBlock = item.blocks.firstOrNull()
    val firstLineHeightSp = if (firstBlock is MarkdownHeading) {
        style.heading(firstBlock.level).lineHeight
    } else {
        style.body.lineHeight
    }
    val topInset = if (firstBlock is MarkdownQuote && !scope.inQuote) 8.dp else 0.dp
    // 在图层内读取显现进度：块开始显现只让标记图层更新，不触发重组。
    val visibility = Modifier.graphicsLayer {
        alpha = if (listMarkerVisible(reveal != null, item.markerRevealKey, reveal?.started?.value)) 1f else 0f
    }
    val markerModifier = visibility
        .padding(end = 6.dp)
        .widthIn(min = width)
    when {
        item.checked != null -> {
            val lineHeight = with(LocalDensity.current) { firstLineHeightSp.toDp() }
            Box(
                modifier = markerModifier
                    .padding(top = topInset)
                    .height(lineHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                CommonIcon(
                    painter = painterResource(
                        if (item.checked) {
                            ImplRes.drawable.ic_tabler_checkbox
                        } else {
                            ImplRes.drawable.ic_tabler_checkbox_off
                        },
                    ),
                    contentDescription = null,
                    size = SizeIconAction,
                    tint = if (item.checked) AppColors.primary else style.markerColor,
                )
            }
        }

        ordered -> AppText(
            text = item.number.toString() + ".",
            style = style.body.copy(fontWeight = FontWeight.Medium),
            color = style.markerColor,
            textAlign = TextAlign.Start,
            modifier = markerModifier.alignByBaseline(),
        )

        else -> {
            val lineHeight = with(LocalDensity.current) { firstLineHeightSp.toDp() }
            val bulletColor = style.markerColor
            val answer = style.tone == MarkdownTone.Answer
            Box(
                modifier = markerModifier
                    .padding(top = topInset)
                    .height(lineHeight)
                    .drawBehind {
                        // 自绘几何圆点替代字体自带的圆点字符，跨字库保持尺寸与视觉重心一致。
                        val diameter = (if (answer) 5.dp else 4.dp).toPx()
                        val center = Offset(x = diameter / 2f + 2.dp.toPx(), y = size.height * 0.52f)
                        when (depth % 3) {
                            0 -> drawCircle(color = bulletColor, radius = diameter / 2f, center = center)
                            1 -> drawCircle(
                                color = bulletColor,
                                radius = diameter / 2f,
                                center = center,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx()),
                            )

                            else -> {
                                val side = (if (answer) 4.dp else 3.5.dp).toPx()
                                drawRoundRect(
                                    color = bulletColor,
                                    topLeft = Offset(center.x - side / 2f, center.y - side / 2f),
                                    size = Size(side, side),
                                    cornerRadius = CornerRadius(1.dp.toPx()),
                                )
                            }
                        }
                    },
            )
        }
    }
}

/**
 * 判断列表标记是否可见。
 *
 * 流式正文里标记与该项第一段文字同时出现；没有文字的空项在显现期间保持隐藏，
 * 避免先冒出孤立的圆点。
 *
 * @param revealActive 是否处于逐字显现
 * @param markerKey 标记关联的文本块标识
 * @param started 已开始显现的块集合
 * @return 应当显示标记时为 true
 * @author Joker.X
 */
internal fun listMarkerVisible(
    revealActive: Boolean,
    markerKey: RevealBlockKey?,
    started: Set<RevealBlockKey>?,
): Boolean = !revealActive || (markerKey != null && started?.contains(markerKey) == true)
