package com.joker.defthand.feature.system.impl.view

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppSettingsUiState
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.demo.api.R as DemoRes
import com.joker.defthand.feature.demo.api.navigation.DemoNavigator
import com.joker.defthand.feature.system.impl.viewmodel.SettingViewModel
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.system.api.R as SystemRes
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup

/**
 * 设置页面路由
 *
 * @param viewModel 设置页面 ViewModel
 * @author Joker.X
 */
@Composable
fun SettingRoute(
    viewModel: SettingViewModel = hiltViewModel(),
) {
    // 收集应用设置状态，驱动设置项展示。
    val settings by viewModel.uiState.collectAsState()
    // 后台常驻开关独立于应用设置持久化。
    val backgroundResident by viewModel.backgroundResident.collectAsState()
    SettingScreen(
        settings = settings,
        backgroundResident = backgroundResident,
        onBackgroundResidentChange = viewModel::setBackgroundResident,
        onThemeModeChange = viewModel::updateThemeMode,
        onKeyColorChange = viewModel::updateKeyColor,
        onPaletteStyleChange = viewModel::updatePaletteStyle,
        onColorSpecChange = viewModel::updateColorSpec,
        onEnableSquircleChange = viewModel::setEnableSquircle,
        onEnableBlurChange = viewModel::setEnableBlur,
        onShowFpsMonitorChange = viewModel::setShowFpsMonitor,
        onEnableScrollEndHapticChange = viewModel::setEnableScrollEndHaptic,
        onAboutClick = viewModel::openAbout,
        onCheckUpdateClick = viewModel::checkUpdate,
    )
}

/**
 * 设置页面
 *
 * @param settings 应用设置状态
 * @param backgroundResident 是否允许应用结束后在后台自动恢复
 * @param onBackgroundResidentChange 后台常驻开关回调
 * @param onThemeModeChange 主题模式变更回调
 * @param onEnableSquircleChange 平滑圆角开关回调
 * @param onEnableBlurChange 材质与模糊开关回调
 * @param onEnableScrollEndHapticChange 滚动边缘触觉开关回调
 * @param onAboutClick About 页面点击回调
 * @param onCheckUpdateClick 检查更新点击回调
 * @author Joker.X
 */
@Composable
fun SettingScreen(
    settings: AppSettingsUiState = AppSettingsUiState(),
    backgroundResident: Boolean = false,
    onBackgroundResidentChange: (Boolean) -> Unit = {},
    onThemeModeChange: (Int) -> Unit = {},
    onKeyColorChange: (Int) -> Unit = {},
    onPaletteStyleChange: (Int) -> Unit = {},
    onColorSpecChange: (Int) -> Unit = {},
    onEnableSquircleChange: (Boolean) -> Unit = {},
    onEnableBlurChange: (Boolean) -> Unit = {},
    onShowFpsMonitorChange: (Boolean) -> Unit = {},
    onEnableScrollEndHapticChange: (Boolean) -> Unit = {},
    onAboutClick: () -> Unit = {},
    onCheckUpdateClick: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(SystemRes.string.nav_settings),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        SettingContent(
            settings = settings,
            backgroundResident = backgroundResident,
            onBackgroundResidentChange = onBackgroundResidentChange,
            contentPadding = paddingValues,
            onThemeModeChange = onThemeModeChange,
            onKeyColorChange = onKeyColorChange,
            onPaletteStyleChange = onPaletteStyleChange,
            onColorSpecChange = onColorSpecChange,
            onEnableSquircleChange = onEnableSquircleChange,
            onEnableBlurChange = onEnableBlurChange,
            onShowFpsMonitorChange = onShowFpsMonitorChange,
            onEnableScrollEndHapticChange = onEnableScrollEndHapticChange,
            onAboutClick = onAboutClick,
            onCheckUpdateClick = onCheckUpdateClick,
        )
    }
}

/**
 * 设置页面内容。
 *
 * 页面按「主题 / 取色 / 材质 / 调试 / 后台 / 关于」分段，每段由一个 [SectionHeading] 与一张
 * [AppCard] 卡片的两个 lazy item 组成；行间分隔线由 [AppListGroup] 统一绘制，
 * 组间距只由 [MiuixPageLazyColumn] 的默认排列提供。
 *
 * @param settings 应用设置状态
 * @param backgroundResident 是否允许应用结束后在后台自动恢复
 * @param onBackgroundResidentChange 后台常驻开关回调
 * @param contentPadding 页面 Scaffold 内容边距
 * @param onThemeModeChange 主题模式变更回调
 * @param onKeyColorChange 动态主题主色变更回调
 * @param onPaletteStyleChange 动态主题调色板变更回调
 * @param onColorSpecChange 动态主题颜色规范变更回调
 * @param onEnableSquircleChange 平滑圆角开关回调
 * @param onEnableBlurChange 材质与模糊开关回调
 * @param onEnableScrollEndHapticChange 滚动边缘触觉开关回调
 * @param onAboutClick 关于页面点击回调
 * @param onCheckUpdateClick 检查更新点击回调
 * @author Joker.X
 */
@Composable
private fun SettingContent(
    settings: AppSettingsUiState,
    backgroundResident: Boolean,
    onBackgroundResidentChange: (Boolean) -> Unit,
    contentPadding: PaddingValues,
    onThemeModeChange: (Int) -> Unit,
    onKeyColorChange: (Int) -> Unit,
    onPaletteStyleChange: (Int) -> Unit,
    onColorSpecChange: (Int) -> Unit,
    onEnableSquircleChange: (Boolean) -> Unit,
    onEnableBlurChange: (Boolean) -> Unit,
    onShowFpsMonitorChange: (Boolean) -> Unit,
    onEnableScrollEndHapticChange: (Boolean) -> Unit,
    onAboutClick: () -> Unit,
    onCheckUpdateClick: () -> Unit,
) {
    val themeItems = stringArrayResource(SystemRes.array.settings_theme_items).toList()
    val keyColorItems = stringArrayResource(SystemRes.array.settings_key_color_items).toList()
    val paletteStyleItems = stringArrayResource(SystemRes.array.settings_palette_style_items).toList()
    val colorSpecItems = stringArrayResource(SystemRes.array.settings_color_spec_items).toList()

    // 动态颜色模式才提供主色、调色板与颜色规范。
    val dynamicColors = settings.themeMode in 3..5

    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        // 页面左右内边距由 MiuixPageLazyColumn 统一提供，区块标题使用 SectionHeading。
        contentPadding = contentPadding,
        // 二级页面由列表叠加系统底部安全区，末项不被系统导航条遮挡。
    ) {
        // 主题：主题模式与帧率监控都属于显示效果；页面首组标题不叠加顶部区块间距。
        item(key = "settings-theme-title") {
            SectionHeading(
                titleResId = SystemRes.string.settings_theme,
                topSpacing = 0.dp,
            )
        }
        item(key = "settings-theme-card") {
            AppCard {
                AppListGroup {
                    item(key = "settings-theme-mode") {
                        AppDropdownPreference(
                            title = stringResource(SystemRes.string.settings_theme_mode),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_palette) },
                            // 菜单项按「固定 / 动态取色」两组着色模式给出图标。
                            itemIcons = listOf(
                                CoreRes.drawable.ic_tabler_device_desktop,
                                CoreRes.drawable.ic_tabler_sun,
                                CoreRes.drawable.ic_tabler_moon,
                                CoreRes.drawable.ic_tabler_palette,
                                CoreRes.drawable.ic_tabler_palette,
                                CoreRes.drawable.ic_tabler_palette,
                            ),
                            summary = stringResource(SystemRes.string.settings_theme_mode_summary),
                            items = themeItems,
                            selectedIndex = settings.themeMode,
                            onSelectedIndexChange = onThemeModeChange,
                        )
                    }
                    item(key = "settings-fps") {
                        AppSwitchPreference(
                            title = stringResource(SystemRes.string.settings_fps),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_gauge) },
                            summary = stringResource(SystemRes.string.settings_fps_summary),
                            checked = settings.showFpsMonitor,
                            onCheckedChange = onShowFpsMonitorChange,
                        )
                    }
                }
            }
        }
        // 取色：主色为主选择，选定主色后才提供调色板样式与颜色规范。
        if (dynamicColors) {
            item(key = "settings-color-title") {
                SectionHeading(titleResId = SystemRes.string.settings_color)
            }
            item(key = "settings-color-card") {
                // 主色切换会增减行，卡片高度由 animateContentSize 过渡。
                AppCard(modifier = Modifier.animateContentSize()) {
                    AppListGroup {
                        item(key = "settings-key-color") {
                            AppDropdownPreference(
                                title = stringResource(SystemRes.string.settings_key_color),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_color_swatch) },
                                summary = stringResource(SystemRes.string.settings_key_color_summary),
                                items = keyColorItems,
                                selectedIndex = settings.keyColor.coerceIn(keyColorItems.indices),
                                onSelectedIndexChange = onKeyColorChange,
                            )
                        }
                        if (settings.keyColor > 0) {
                            item(key = "settings-palette-style") {
                                AppDropdownPreference(
                                    title = stringResource(SystemRes.string.settings_palette_style),
                                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_color_filter) },
                                    summary = stringResource(SystemRes.string.settings_palette_style_summary),
                                    items = paletteStyleItems,
                                    selectedIndex = settings.paletteStyle.coerceIn(paletteStyleItems.indices),
                                    onSelectedIndexChange = onPaletteStyleChange,
                                )
                            }
                            item(key = "settings-color-spec") {
                                AppDropdownPreference(
                                    title = stringResource(SystemRes.string.settings_color_spec),
                                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_contrast) },
                                    summary = stringResource(SystemRes.string.settings_color_spec_summary),
                                    items = colorSpecItems,
                                    selectedIndex = settings.colorSpec.coerceIn(colorSpecItems.indices),
                                    onSelectedIndexChange = onColorSpecChange,
                                )
                            }
                        }
                    }
                }
            }
        }
        // 材质：平滑圆角、材质模糊与滚动边缘触感都是渲染与反馈效果。
        item(key = "settings-material-title") {
            SectionHeading(titleResId = SystemRes.string.settings_material)
        }
        item(key = "settings-material-card") {
            AppCard {
                AppListGroup {
                    // 平滑圆角与材质模糊依赖运行时 Shader 能力，设备生命周期内固定。
                    if (isRuntimeShaderSupported()) {
                        item(key = "settings-squircle") {
                            AppSwitchPreference(
                                title = stringResource(SystemRes.string.settings_squircle),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_border_radius) },
                                summary = stringResource(SystemRes.string.settings_squircle_summary),
                                checked = settings.enableSquircle,
                                onCheckedChange = onEnableSquircleChange,
                            )
                        }
                        item(key = "settings-blur") {
                            AppSwitchPreference(
                                title = stringResource(SystemRes.string.settings_blur),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_blur) },
                                summary = stringResource(SystemRes.string.settings_blur_summary),
                                checked = settings.enableBlur,
                                onCheckedChange = onEnableBlurChange,
                            )
                        }
                    }
                    item(key = "settings-haptic") {
                        AppSwitchPreference(
                            title = stringResource(SystemRes.string.settings_haptic),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_ripple) },
                            summary = stringResource(SystemRes.string.settings_haptic_summary),
                            checked = settings.enableScrollEndHaptic,
                            onCheckedChange = onEnableScrollEndHapticChange,
                        )
                    }
                }
            }
        }
        // 调试示例入口
        item(key = "settings-debug-title") {
            SectionHeading(titleResId = SystemRes.string.settings_debug)
        }
        item(key = "settings-debug-card") {
            AppCard {
                AppListGroup {
                    item(key = "settings-list-guide") {
                        AppArrowPreference(
                            title = stringResource(DemoRes.string.guide_list),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_list_check) },
                            summary = stringResource(DemoRes.string.guide_list_summary),
                            onClick = DemoNavigator::toListGuide,
                        )
                    }
                    item(key = "settings-form-guide") {
                        AppArrowPreference(
                            title = stringResource(DemoRes.string.guide_form),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_pencil) },
                            summary = stringResource(DemoRes.string.guide_form_summary),
                            onClick = DemoNavigator::toFormGuide,
                        )
                    }
                    item(key = "settings-composer-states") {
                        AppArrowPreference(
                            title = stringResource(SystemRes.string.settings_composer_states),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_cursor_text) },
                            summary = stringResource(SystemRes.string.settings_composer_states_summary),
                            onClick = DemoNavigator::toComposerStates,
                        )
                    }
                }
            }
        }
        item(key = "settings-background-title") {
            SectionHeading(titleResId = SystemRes.string.settings_background)
        }
        item(key = "settings-background-card") {
            AppCard {
                AppListGroup {
                    item(key = "settings-background-resident") {
                        AppSwitchPreference(
                            title = stringResource(SystemRes.string.settings_background_resident),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_arrow_back_up) },
                            summary = stringResource(SystemRes.string.settings_background_resident_summary),
                            checked = backgroundResident,
                            onCheckedChange = onBackgroundResidentChange,
                        )
                    }
                }
            }
        }
        item(key = "settings-about-title") {
            SectionHeading(titleResId = CoreRes.string.settings_about)
        }
        item(key = "settings-about-card") {
            AppCard {
                AppListGroup {
                    item(key = "settings-about") {
                        AppArrowPreference(
                            title = stringResource(CoreRes.string.settings_about),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_info_circle) },
                            summary = stringResource(SystemRes.string.settings_about_summary),
                            onClick = onAboutClick,
                        )
                    }
                    item(key = "settings-update-check") {
                        AppArrowPreference(
                            title = stringResource(SystemRes.string.update_check),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_download) },
                            summary = stringResource(SystemRes.string.update_check_summary),
                            onClick = onCheckUpdateClick,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 设置页面浅色预览
 */
@ScreenPreview
@Composable
private fun SettingScreenPreview() {
    AppTheme {
        SettingScreen()
    }
}

/**
 * 设置页面深色预览
 */
@ScreenPreviewDark
@Composable
private fun SettingScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        SettingScreen()
    }
}
