package com.joker.defthand.core.ui.component.sheet

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea

/**
 * 底部弹出层内容的下方留白高度。
 *
 * 取系统导航条与页面底部安全区的较大值，供面板内容在末项后留出安全距离。
 * 键盘避让不参与计算：面板由 [AppBottomSheetHost] 交由 COUI 的 defaultWindowInsetsPadding
 * 统一抬升，内容再叠加一次键盘高度会把面板撑到最大高度并裁掉正文。
 *
 * @return 内容底部需要留出的高度
 * @author Joker.X
 */
@Composable
fun sheetBottomSpace(): Dp = maxOf(
    bottomSafeArea(),
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
)
