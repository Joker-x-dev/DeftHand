package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryDefaults
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType

/**
 * 设置分组标题。页面已提供卡片外边距，标题使用 COUI 卡片内侧的小边距档。
 * @param title 标题
 * @param modifier 布局修饰符
 * @param endWidget 右侧操作区
 */
@Composable
fun AppPreferenceCategory(
    title: String,
    modifier: Modifier = Modifier,
    endWidget: (@Composable RowScope.() -> Unit)? = null,
) {
    PreferenceCategory(
        title = title,
        modifier = modifier,
        marginStartType = PreferenceCategoryMarginStartType.Small,
        endWidget = endWidget,
    )
}

/**
 * 设置分组标题的文字按钮，点击范围、圆角和按压反馈由 COUI 提供。
 * @param text 按钮文案
 * @param color 文字颜色，默认使用设置分组操作色
 * @param onClick 点击回调
 */
@Composable
fun AppCategoryTextButton(
    text: String,
    color: Color = PreferenceCategoryDefaults.textButtonColor(),
    onClick: () -> Unit,
) {
    PreferenceCategoryDefaults.TextButton(text = text, color = color, onClick = onClick)
}
