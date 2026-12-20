package com.joker.defthand.core.ui.component.preference

import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.preference.ButtonPreference

/**
 * 行尾带独立小按钮的设置项，按钮的尺寸、颜色和按压反馈沿用 COUI。
 * @param title 行标题
 * @param buttonText 按钮文案
 * @param onButtonClick 按钮操作
 * @param summary 摘要
 * @param onClick 行点击操作
 */
@Composable
fun AppButtonPreference(
    title: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    summary: String? = null,
    onClick: (() -> Unit)? = null,
) {
    ButtonPreference(
        title = title,
        buttonText = buttonText,
        onButtonClick = onButtonClick,
        summary = summary,
        onClick = onClick,
    )
}
