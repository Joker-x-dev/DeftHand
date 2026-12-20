package com.joker.defthand.core.ui.component.preference

import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.preference.StatusSwitchingPreference

/**
 * 行尾在状态文字和进度指示器之间切换的设置项。
 * @param title 标题
 * @param status 状态文字
 * @param switching 是否正在切换
 * @param summary 操作说明
 * @param onClick 点击操作
 */
@Composable
fun AppStatusSwitchingPreference(
    title: String,
    status: String,
    switching: Boolean,
    summary: String? = null,
    onClick: (() -> Unit)? = null,
) {
    StatusSwitchingPreference(
        title = title,
        status = status,
        switching = switching,
        summary = summary,
        onClick = onClick,
    )
}
