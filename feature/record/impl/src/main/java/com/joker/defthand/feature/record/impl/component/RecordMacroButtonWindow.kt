package com.joker.defthand.feature.record.impl.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.impl.service.RecordPlayer
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import io.github.suqi8.coui.kmp.squircle.squircleBorder
import io.github.suqi8.coui.kmp.squircle.squircleSurface

/**
 * 宏悬浮按键列。
 *
 * 所有已启用的宏各渲染一个按键，纵向排列互不重叠；整列作为一个窗口整体拖动，
 * 单个按键点击即回放对应宏。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordMacroButtonWindow(modifier: Modifier = Modifier) {
    val macros by RecordMacroState.macrosFlow.collectAsState()
    val playingMacroId by RecordPlayer.playingMacroIdFlow.collectAsState()
    val enabledMacros = remember(macros) { macros.filter { it.enabled } }
    // 面板展开时让位，避免按键压在面板之上
    val panelExpanded by RecordMacroState.panelExpandedFlow.collectAsState()
    if (panelExpanded || enabledMacros.isEmpty()) return
    Column(
        modifier = modifier
            .then(LocalWindowGesture.current)
            .padding(SpaceHorizontalXSmall),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
    ) {
        enabledMacros.forEach { macro ->
            RecordMacroKey(macro = macro, playing = macro.id == playingMacroId)
        }
    }
}

/**
 * 单个宏悬浮按键。
 *
 * 大小与透明度取自该宏的按键外观设置。
 *
 * @param macro 目标宏
 * @param playing 是否正在回放
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun RecordMacroKey(macro: RecordMacro, playing: Boolean, modifier: Modifier = Modifier) {
    val height = (36 * macro.appearance.size / 100).dp
    val accent = windowAccent()
    val containerColor = if (playing) accent else WindowPalette.surface
    Box(
        modifier = modifier
            .widthIn(min = 56.dp)
            .height(height)
            .squircleSurface(
                color = containerColor.copy(alpha = macro.appearance.alpha / 100f),
                cornerRadius = 8.dp,
            )
            .squircleBorder(
                width = 1.dp,
                color = if (playing) accent else WindowPalette.border,
                cornerRadius = 8.dp,
            )
            .clickable { RecordPlayer.play(macro) }
            .padding(horizontal = SpaceHorizontalMedium),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = macro.name,
            color = Color.White,
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 宏按键深色预览。
 *
 * 悬浮窗外观固定为深色，只提供深色预览；渲染单个按键，不读取进程级宏状态。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RecordMacroKeyPreviewDark() {
    AppTheme(darkTheme = true) {
        RecordMacroKey(
            macro = RecordMacro(
                id = "1",
                name = stringResource(RecordRes.string.record_preview_macro_name),
                categoryId = RecordMacroState.ALL_CATEGORY_ID,
                enabled = true,
            ),
            playing = true,
        )
    }
}
