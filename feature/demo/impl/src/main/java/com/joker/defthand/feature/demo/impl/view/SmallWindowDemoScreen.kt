package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CoroutineScope
import com.joker.defthand.feature.demo.api.R
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.floating.AppFloatingButton
import com.joker.defthand.core.ui.component.floating.FloatingButtonTone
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
        SmallWindowDebugContent(contentPadding = paddingValues, scope = rememberCoroutineScope(), autoStart = true)
    }
}

/**
 * 小窗调试页内容。
 *
 * 自检画面由真实悬浮小窗呈现，画中画页签仅在点击自检按钮后建屏。
 *
 * @param contentPadding 页面安全区边距
 * @param scope 自检任务所属页面的协程作用域
 * @param autoStart 独立调试入口首次进入是否执行自检
 * @param header 画中画页签
 * @author Joker.X
 */
@Composable
internal fun SmallWindowDebugContent(
    contentPadding: PaddingValues,
    scope: CoroutineScope,
    autoStart: Boolean = false,
    header: (@Composable () -> Unit)? = null,
) {
    // 最近的自检日志
    val logs by SmallWindowProbe.logs.collectAsState()
    // 虚拟屏标识，未建屏时为 -1
    val displayId by SmallWindowProbe.displayId.collectAsState()
    // 自检期间禁用重复启动与释放
    val running by SmallWindowProbe.running.collectAsState()
    val preview = LocalInspectionMode.current

    // 预览及页签切换不创建虚拟屏。
    LaunchedEffect(Unit) {
        if (autoStart && !preview && SmallWindowProbe.displayId.value == -1 && !SmallWindowProbe.running.value) {
            SmallWindowProbe.runSelfTest(DEFAULT_TARGET_PACKAGE)
        }
    }

    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (header != null) {
            item { header() }
            item { AppText(stringResource(R.string.fx_probe_hint), level = AppTextLevel.SECONDARY) }
        }
        item {
            SectionHeading(titleText = stringResource(R.string.fx_probe), topSpacing = 0.dp)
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
                        text = if (displayId == -1) stringResource(R.string.fx_no_display) else stringResource(R.string.fx_display_id, displayId),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacePaddingSmall)) {
                        AppFloatingButton(
                            text = stringResource(when {
                                running -> R.string.fx_testing
                                displayId == -1 -> R.string.fx_start_test
                                else -> R.string.fx_retry_test
                            }),
                            onClick = {
                                scope.launch {
                                    SmallWindowProbe.release()
                                    SmallWindowProbe.runSelfTest(DEFAULT_TARGET_PACKAGE)
                                }
                            },
                            enabled = !running,
                            modifier = Modifier.weight(1f),
                        )
                        AppFloatingButton(
                            text = stringResource(R.string.fx_release),
                            tone = FloatingButtonTone.Secondary,
                            onClick = { scope.launch { SmallWindowProbe.release() } },
                            enabled = !running && displayId != -1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    // 没有真实任务时用按钮补发落点，验证小窗内的点击反馈与坐标映射。
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacePaddingSmall)) {
                        listOf(
                            "点击" to R.string.fx_mock_tap,
                            "滑动" to R.string.fx_mock_swipe,
                            "输入" to R.string.fx_mock_input,
                        ).forEach { (kind, label) ->
                            AppFloatingButton(
                                text = stringResource(label),
                                tone = FloatingButtonTone.Secondary,
                                onClick = { SmallWindowProbe.emitMockMark(kind) },
                                enabled = displayId != -1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        item {
            SectionHeading(titleText = stringResource(R.string.fx_logs))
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
