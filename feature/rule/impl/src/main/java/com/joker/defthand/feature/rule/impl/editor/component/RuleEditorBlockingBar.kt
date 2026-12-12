package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 编辑模式阻断提示栏。
 *
 * 编辑模式实时落盘、没有保存按钮，因此「这次改动为什么没有写进订阅」只能在这里说明；
 * 没有问题时不渲染任何内容，页面不留空白条。
 *
 * @param blockingMessages 阻断写盘的问题文案
 * @author Joker.X
 */
@Composable
fun RuleEditorBlockingBar(blockingMessages: List<String>) {
    if (blockingMessages.isEmpty()) return
    // 底部安全区由调用页的底部栏容器统一追加，避免与吸底按钮叠加出多余间距
    AppColumn(padding = SpaceHorizontalMedium) {
        // 阻断类问题会让字段在落盘后被丢弃，必须把具体原因说明白。
        AppText(
            text = stringResource(RuleRes.string.rule_editor_issue_blocking, blockingMessages.size),
            level = AppTextLevel.LABEL,
            color = AppColors.error,
        )
        blockingMessages.forEach { message ->
            AppText(
                text = message,
                level = AppTextLevel.LABEL,
                color = AppColors.error,
            )
        }
    }
}

/**
 * 阻断提示栏浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorBlockingBarPreview() {
    AppTheme {
        RuleEditorBlockingBar(
            blockingMessages = listOf("规则组 key 1 已被同作用域的其它规则组占用"),
        )
    }
}
