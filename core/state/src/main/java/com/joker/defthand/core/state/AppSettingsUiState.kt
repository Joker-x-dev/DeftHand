package com.joker.defthand.core.state

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class AppSettingsUiState(
    /**
     * COUI 主题模式索引：0 系统、1 浅色、2 深色、3 动态系统、4 动态浅色、5 动态深色。
    */
    val themeMode: Int = 0,
    /** 动态主题主色索引。 */
    val keyColor: Int = 0,
    /** 动态主题调色板样式索引。 */
    val paletteStyle: Int = 0,
    /** 动态主题颜色规范索引。 */
    val colorSpec: Int = 0,
    /** 是否显示实时帧率监控。 */
    val showFpsMonitor: Boolean = false,
    /** 是否启用平滑圆角：开启后用 COUI 超椭圆圆角代替圆弧圆角。 */
    val enableSquircle: Boolean = true,
    /** 是否启用材质与模糊：COUI 17 的模糊栏、面板、菜单与按钮。 */
    val enableBlur: Boolean = true,
    /** 是否启用滚动边缘触感：列表滚到尽头时振动。 */
    val enableScrollEndHaptic: Boolean = true,
    /** 应用列表排序方式索引，对应 [com.joker.defthand.core.model.entity.AppSortOption]。 */
    val appSortOption: Int = 0,
    /** 应用列表分组筛选标记值，对应 [com.joker.defthand.core.model.entity.AppGroupOption]。 */
    val appGroupFlags: Int = 3,
    /** 应用列表是否只显示白名单应用。 */
    val showWhiteListOnly: Boolean = false,
    /** 应用规则组配置页排序方式索引，取值由规则模块的排序选项定义。 */
    val appRuleSort: Int = 0,
    /** 应用规则组配置页是否显示未启用的规则组。 */
    val showDisabledRule: Boolean = false,
)

/** 当前应用设置，供页面骨架读取全局交互配置。 */
val LocalAppSettings = compositionLocalOf { AppSettingsUiState() }
