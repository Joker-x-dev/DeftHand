package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.impl.smallwindow.SmallWindowProbe
import kotlinx.coroutines.launch
import com.joker.defthand.core.ui.component.card.AppCard

/** 默认启动到虚拟屏的目标应用。 */
private const val DEFAULT_TARGET_PACKAGE = "com.android.settings"

/**
 * 小窗调试页路由。
 *
 * @author Joker.X
 */
@Composable
fun SmallWindowDemoRoute() {
    SmallWindowDemoScreen()
}

/**
 * 小窗调试页骨架。
 *
 * @author Joker.X
 */
@Composable
fun SmallWindowDemoScreen() {
    AppScaffold(
        titleText = "小窗调试",
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        SmallWindowDebugContent(contentPadding = paddingValues)
    }
}

/**
 * 小窗调试页内容。
 *
 * 进入页面即自动跑一次完整自检，随后展示每一步的原始结论；画面本身由悬浮小窗呈现。
 *
 * @param contentPadding 页面安全区边距
 * @author Joker.X
 */
@Composable
private fun SmallWindowDebugContent(contentPadding: PaddingValues) {
    val logs by SmallWindowProbe.logs.collectAsState()
    val displayId by SmallWindowProbe.displayId.collectAsState()
    val running by SmallWindowProbe.running.collectAsState()
    val scope = rememberCoroutineScope()

    // 首次进入自动跑一次，便于直接看结果；之后由按钮手动触发。
    LaunchedEffect(Unit) {
        if (SmallWindowProbe.displayId.value == -1 && !SmallWindowProbe.running.value) {
            SmallWindowProbe.runSelfTest(DEFAULT_TARGET_PACKAGE)
        }
    }

    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item {
            SectionHeading(titleText = "自检", topSpacing = 0.dp)
        }
        item {
            AppCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SpacePaddingMedium),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    AppText(
                        text = "屏号：${if (displayId == -1) "未建屏" else displayId.toString()}",
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(SpacePaddingSmall)) {
                        AppButton(text = if (running) "执行中…" else "重新自检",
                            onClick = {
                                scope.launch {
                                    SmallWindowProbe.release()
                                    SmallWindowProbe.runSelfTest(DEFAULT_TARGET_PACKAGE)
                                }
                            },
                            enabled = !running,
                            style = AppButtonStyle.OUTLINED
                        )
                        AppButton(text = "释放",
                            onClick = { scope.launch { SmallWindowProbe.release() } },
                            enabled = !running,
                            style = AppButtonStyle.OUTLINED
                        )
                    }
                    // 没有真实任务时用按钮补发落点，验证小窗内的点击反馈与坐标映射。
                    Row(horizontalArrangement = Arrangement.spacedBy(SpacePaddingSmall)) {
                        listOf("点击", "滑动", "输入").forEach { kind ->
                            AppButton(text = "模拟$kind",
                                onClick = { SmallWindowProbe.emitMockMark(kind) },
                                enabled = displayId != -1,
                                style = AppButtonStyle.OUTLINED
                            )
                        }
                    }
                }
            }
        }
        item {
            SectionHeading(titleText = "日志")
        }
        items(count = logs.size) { index ->
            AppText(
                text = logs[index],
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = SpacePaddingMedium, vertical = 2.dp),
            )
        }
    }
}

/** 小窗调试页浅色预览。 */
@ScreenPreview
@Composable
private fun SmallWindowDemoPreview() {
    AppTheme { SmallWindowDemoScreen() }
}

/** 小窗调试页深色预览。 */
@ScreenPreviewDark
@Composable
private fun SmallWindowDemoPreviewDark() {
    AppTheme(darkTheme = true) { SmallWindowDemoScreen() }
}
