package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 列表底部的主题色新增按钮。
 *
 * 新增是列表页的主要动作，使用主题色整宽按钮，与条目上的次要操作区分开。
 *
 * @param textResId 按钮文案资源 ID
 * @param onClick 点击回调
 * @param enabled 是否可用
 * @author Joker.X
 */
@Composable
fun RuleEditorAddButton(
    textResId: Int,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    AppButton(text = stringResource(textResId),
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * 新增按钮浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorAddButtonPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpaceHorizontalMedium,
        ) {
            RuleEditorAddButton(
                textResId = android.R.string.ok,
                onClick = {},
            )
        }
    }
}
