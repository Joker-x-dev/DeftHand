package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall as VS
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall as VXS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.skeleton.SkeletonBlock
import com.joker.defthand.core.ui.component.skeleton.SkeletonTextLine
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 对话历史加载骨架。

 * 切换会话时消息还没读出来，先按聊天的布局节律铺几条占位，避免出现一瞬空白：
 * 左侧助手正文用长条、右侧用户气泡用短条，条数与间距都和真实消息接近。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AiChatSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SpaceHorizontalLarge),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        // 助手正文：三行不等的长条，模拟一段回答的段落长度。
        repeat(ASSISTANT_LINES.size) { index ->
            SkeletonTextLine(
                modifier = Modifier.padding(top = if (index == 0) SpaceVerticalXSmall else 0.dp),
                widthFraction = ASSISTANT_LINES[index],
            )
        }
        VS()
        // 用户气泡：靠右的短条，宽度不等，避免看起来像整齐的表格。
        repeat(USER_LINES.size) { index ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                SkeletonBlock(
                    modifier = Modifier
                        .widthIn(max = 220.dp)
                        .width(USER_LINES[index].dp)
                        .height(BUBBLE_HEIGHT),
                    shape = ShapeMedium,
                )
            }
            if (index == 0) VXS()
        }
    }
}

/**
 * 思考中的助手气泡。
 *
 * 消息发出后立刻出现，用三点脉动替代静态文字，让「已经在处理」这件事可见。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AiThinkingBubble(
    modifier: Modifier = Modifier,
    text: String = stringResource(AiRes.string.ai_chat_thinking_placeholder),
) {
    // 与助手正文同边距同基线：从提示切到首字时行高不变，视觉上连续。
    AiThinkingIndicator(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalSmall),
    )
}

/** 助手骨架行宽度比例。 */
private val ASSISTANT_LINES = listOf(1f, 0.92f, 0.62f)

/** 用户骨架条宽度（dp）。 */
private val USER_LINES = listOf(150, 96)

/** 用户骨架条高度。 */
private val BUBBLE_HEIGHT = 40.dp

/**
 * 聊天骨架与思考气泡浅色/深色预览。
 *
 * 骨架在等待首字时展示，思考气泡在正文开始前展示，两者共用同一组间距。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiChatSkeletonPreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(vertical = SpaceVerticalSmall),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            AiChatSkeleton()
            AiThinkingBubble()
        }
    }
}
