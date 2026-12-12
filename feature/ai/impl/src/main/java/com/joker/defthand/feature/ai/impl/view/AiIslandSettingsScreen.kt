package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.api.model.AiIslandCameraPosition
import com.joker.defthand.feature.ai.api.model.AiIslandConfig
import com.joker.defthand.feature.ai.impl.state.AiIslandPreviewState
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.preview.previewIslandConfig
import com.joker.defthand.feature.ai.impl.viewmodel.AiIslandSettingsViewModel
import kotlin.math.roundToInt
import io.github.suqi8.coui.kmp.preference.SliderPreference
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup

/**
 * 灵动岛设置页路由入口。
 *
 * 进入页面即开启灵动岛预览：灵动岛悬浮窗会在应用前台也**真实悬浮在屏幕顶部摄像头位置**，
 * 边调滑块边看效果；离开页面时关闭预览。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun AiIslandSettingsRoute(
    viewModel: AiIslandSettingsViewModel = hiltViewModel(),
) {
    // 灵动岛外观配置。
    val config by viewModel.config.collectAsState()

    DisposableEffect(Unit) {
        AiIslandPreviewState.start()
        onDispose { AiIslandPreviewState.stop() }
    }

    AiIslandSettingsScreen(
        config = config,
        onCameraPositionChange = viewModel::onCameraPositionChange,
        onOffsetXChange = viewModel::onOffsetXChange,
        onOffsetYChange = viewModel::onOffsetYChange,
        onWidthChange = viewModel::onWidthChange,
        onCameraGapChange = viewModel::onCameraGapChange,
        onHeightChange = viewModel::onHeightChange,
        onCornerChange = viewModel::onCornerChange,
        onReset = viewModel::onReset,
    )
}

/**
 * 灵动岛设置页骨架。
 *
 * 灵动岛在屏幕顶部实时显示，页面只提供挖孔位置与尺寸调节；改动即时生效并持久化。
 *
 * @param config 灵动岛配置
 * @param onCameraPositionChange 摄像头位置变化回调
 * @param onOffsetXChange 水平偏移变化回调
 * @param onOffsetYChange 顶部边距变化回调
 * @param onWidthChange 宽度变化回调
 * @param onCameraGapChange 挖孔让位宽度变化回调
 * @param onHeightChange 高度变化回调
 * @param onCornerChange 圆角变化回调
 * @param onReset 恢复默认回调
 * @author Joker.X
 */
@Composable
fun AiIslandSettingsScreen(
    config: AiIslandConfig = AiIslandConfig(),
    onCameraPositionChange: (AiIslandCameraPosition) -> Unit = {},
    onOffsetXChange: (Int) -> Unit = {},
    onOffsetYChange: (Int) -> Unit = {},
    onWidthChange: (Int) -> Unit = {},
    onCameraGapChange: (Int) -> Unit = {},
    onHeightChange: (Int) -> Unit = {},
    onCornerChange: (Int) -> Unit = {},
    onReset: () -> Unit = {},
) {
    // 恢复默认前二次确认，避免误触覆盖已调整的位置与尺寸。
    val resetLabel = stringResource(AiRes.string.ai_island_reset)
    val resetDescription = stringResource(AiRes.string.ai_island_reset_summary)
    AppScaffold(
        titleText = stringResource(AiRes.string.ai_island_settings),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
        topBarActions = {
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_restore),
                contentDescription = resetLabel,
                onClick = {
                    AppDialogState.confirm(
                        title = resetLabel,
                        summary = resetDescription,
                        onConfirm = onReset,
                    )
                },
            )
        },
    ) { paddingValues ->
        AiIslandSettingsContent(
            contentPadding = paddingValues,
            config = config,
            onCameraPositionChange = onCameraPositionChange,
            onOffsetXChange = onOffsetXChange,
            onOffsetYChange = onOffsetYChange,
            onWidthChange = onWidthChange,
            onCameraGapChange = onCameraGapChange,
            onHeightChange = onHeightChange,
            onCornerChange = onCornerChange,
        )
    }
}

/**
 * 灵动岛设置页内容。
 *
 * @param contentPadding 页面安全区边距
 * @param config 灵动岛配置
 * @param onCameraPositionChange 摄像头位置变化回调
 * @param onOffsetXChange 水平偏移变化回调
 * @param onOffsetYChange 顶部边距变化回调
 * @param onWidthChange 宽度变化回调
 * @param onCameraGapChange 挖孔让位宽度变化回调
 * @param onHeightChange 高度变化回调
 * @param onCornerChange 圆角变化回调
 * @author Joker.X
 */
@Composable
private fun AiIslandSettingsContent(
    contentPadding: PaddingValues,
    config: AiIslandConfig,
    onCameraPositionChange: (AiIslandCameraPosition) -> Unit,
    onOffsetXChange: (Int) -> Unit,
    onOffsetYChange: (Int) -> Unit,
    onWidthChange: (Int) -> Unit,
    onCameraGapChange: (Int) -> Unit,
    onHeightChange: (Int) -> Unit,
    onCornerChange: (Int) -> Unit,
) {
    // 摄像头位置选项，顺序与 [AiIslandCameraPosition] 枚举一致。
    val cameraPositionItems = AiIslandCameraPosition.entries.map { stringResource(cameraPositionTitle(it)) }
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item {
            // 挖孔位置：下拉选择，选中项直接写入配置。
            AppCard {
                AppDropdownPreference(
                    title = stringResource(AiRes.string.ai_island_camera_position),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_picture_in_picture) },
                    // 菜单项图标与挖孔位置的枚举顺序一致。
                    itemIcons = AiIslandCameraPosition.entries.map {
                        when (it) {
                            AiIslandCameraPosition.CENTER -> AiImplRes.drawable.ic_tabler_align_center
                            AiIslandCameraPosition.LEFT -> AiImplRes.drawable.ic_tabler_align_left
                            AiIslandCameraPosition.RIGHT -> AiImplRes.drawable.ic_tabler_align_right
                        }
                    },
                    items = cameraPositionItems,
                    selectedIndex = AiIslandCameraPosition.entries
                        .indexOf(config.cameraPosition)
                        .coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        AiIslandCameraPosition.entries.getOrNull(index)?.let(onCameraPositionChange)
                    },
                )
            }
        }
        item {
            AppCard {
                // 六个滑杆同属尺寸调节分组，行间分隔线与行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item {
                        IslandSlider(
                            title = stringResource(AiRes.string.ai_island_offset_x),
                            value = config.offsetXDp,
                            range = AiIslandConfig.OFFSET_X_RANGE,
                            onValueChange = onOffsetXChange,
                        )
                    }
                    item {
                        IslandSlider(
                            title = stringResource(AiRes.string.ai_island_offset_y),
                            value = config.offsetYDp,
                            range = AiIslandConfig.OFFSET_Y_RANGE,
                            onValueChange = onOffsetYChange,
                        )
                    }
                    item {
                        IslandSlider(
                            title = stringResource(AiRes.string.ai_island_width),
                            value = config.widthDp,
                            range = AiIslandConfig.WIDTH_RANGE,
                            onValueChange = onWidthChange,
                        )
                    }
                    item {
                        IslandSlider(
                            title = stringResource(AiRes.string.ai_island_camera_gap),
                            value = config.cameraGapDp,
                            range = AiIslandConfig.CAMERA_GAP_RANGE,
                            onValueChange = onCameraGapChange,
                        )
                    }
                    item {
                        IslandSlider(
                            title = stringResource(AiRes.string.ai_island_height),
                            value = config.heightDp,
                            range = AiIslandConfig.HEIGHT_RANGE,
                            onValueChange = onHeightChange,
                        )
                    }
                    item {
                        IslandSlider(
                            title = stringResource(AiRes.string.ai_island_corner),
                            value = config.cornerDp,
                            range = AiIslandConfig.CORNER_RANGE,
                            onValueChange = onCornerChange,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 单项滑块设置行。
 *
 * @param title 名称
 * @param value 当前值
 * @param range 取值范围
 * @param onValueChange 值变化回调
 * @author Joker.X
 */
@Composable
private fun IslandSlider(
    title: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
) {
    SliderPreference(
        title = title,
        value = value.toFloat(),
        valueText = value.toString(),
        valueRange = range.first.toFloat()..range.last.toFloat(),
        onValueChange = { onValueChange(it.roundToInt()) },
    )
}

/**
 * 摄像头位置标题文案资源。
 *
 * @param position 位置
 * @return 字符串资源 id
 * @author Joker.X
 */
private fun cameraPositionTitle(position: AiIslandCameraPosition): Int = when (position) {
    AiIslandCameraPosition.CENTER -> AiRes.string.ai_island_camera_center
    AiIslandCameraPosition.LEFT -> AiRes.string.ai_island_camera_left
    AiIslandCameraPosition.RIGHT -> AiRes.string.ai_island_camera_right
}

/**
 * 灵动岛设置页浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiIslandSettingsScreenPreview() {
    AppTheme {
        AiIslandSettingsScreen(config = previewIslandConfig)
    }
}

/**
 * 灵动岛设置页深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiIslandSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiIslandSettingsScreen(config = previewIslandConfig)
    }
}
