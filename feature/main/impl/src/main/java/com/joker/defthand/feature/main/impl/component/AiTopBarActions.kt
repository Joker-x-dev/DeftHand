package com.joker.defthand.feature.main.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.main.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.core.ui.component.button.CircleIconButton
import com.joker.defthand.feature.main.api.R as MainRes
import com.joker.defthand.core.resource.R as CoreRes

/**
 * AI 模式的顶栏右侧动作。
 *
 * 提供新建对话与设置两个入口；设置属于无参数跳转，直接调用模块 Navigator。
 *
 * @param onNewConversation 新建对话回调
 * @author Joker.X
 */
@Composable
fun AiTopBarActions(
    onNewConversation: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
        CircleIconButton(
            // 气泡带加号的图标表达「新建对话」，与各家的对话列表入口一致。
            painter = painterResource(MainRes.drawable.ic_tabler_message_2_plus),
            contentDescription = stringResource(MainRes.string.ai_conversation_new),
            onClick = onNewConversation,
        )
        CircleIconButton(
            painter = painterResource(MainRes.drawable.ic_tabler_settings),
            contentDescription = stringResource(CoreRes.string.ai_settings),
            onClick = { AiNavigator.toSettings() },
        )
    }
}

/**
 * AI 模式顶栏动作浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiTopBarActionsPreview() {
    AppTheme {
        AiTopBarActions(onNewConversation = {})
    }
}