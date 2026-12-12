package com.joker.defthand.core.data.state

import com.joker.defthand.core.data.repository.AppSettingsStoreRepository
import com.joker.defthand.core.state.AppSettingsUiState
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.state.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * 应用设置状态持有者
 *
 * @param appSettingsStoreRepository 应用设置本地存储仓库
 * @param applicationScope 应用级协程作用域
 */
@Singleton
class AppSettingsState @Inject constructor(
    private val appSettingsStoreRepository: AppSettingsStoreRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {
    private val _uiState = MutableStateFlow(AppSettingsUiState())
    private val persistenceMutex = Mutex()

    /** 应用规则白名单，独立于设置项单独持久化。 */
    private val _whiteListState = MutableStateFlow<Set<String>>(emptySet())

    /**
     * 对外暴露的只读应用设置状态。
     */
    val uiState: StateFlow<AppSettingsUiState> = _uiState.asStateFlow()

    /**
     * 对外暴露的只读应用规则白名单。
     */
    val whiteListState: StateFlow<Set<String>> = _whiteListState.asStateFlow()

    /**
     * 从 MMKV 恢复应用设置与白名单。
     */
    fun initialize() {
        applicationScope.launch {
            appSettingsStoreRepository.getSettings()?.let { settings ->
                _uiState.value = settings
            }
        }
        applicationScope.launch {
            _whiteListState.value = appSettingsStoreRepository.getWhiteList()
        }
    }

    /**
     * 更新主题模式
     *
     * @param value COUI 主题模式索引
    */
    fun updateThemeMode(value: Int) {
        update { it.copy(themeMode = value.coerceIn(0, 5)) }
    }

    /** 更新布尔型显示设置。 */
    fun updateDisplaySettings(
        enableSquircle: Boolean? = null,
        enableBlur: Boolean? = null,
        enableScrollEndHaptic: Boolean? = null,
        showFpsMonitor: Boolean? = null,
    ) {
        update {
            it.copy(
                enableSquircle = enableSquircle ?: it.enableSquircle,
                enableBlur = enableBlur ?: it.enableBlur,
                enableScrollEndHaptic = enableScrollEndHaptic ?: it.enableScrollEndHaptic,
                showFpsMonitor = showFpsMonitor ?: it.showFpsMonitor,
            )
        }
    }

    /**
     * 更新动态主题主色。
     *
     * @param value 主题主色的整数表示
     */
    fun updateKeyColor(value: Int) = update { it.copy(keyColor = value.coerceAtLeast(0)) }

    /**
     * 更新动态主题调色板样式。
     *
     * @param value COUI 调色板样式索引
     */
    fun updatePaletteStyle(value: Int) = update { it.copy(paletteStyle = value.coerceAtLeast(0)) }

    /**
     * 更新动态主题颜色规范。
     *
     * @param value COUI 颜色规范索引
     */
    fun updateColorSpec(value: Int) = update { it.copy(colorSpec = value.coerceAtLeast(0)) }

    /**
     * 更新应用规则白名单。
     *
     * @param packages 白名单应用包名集合
     */
    fun updateWhiteListPackages(packages: Set<String>) {
        _whiteListState.value = packages
        applicationScope.launch {
            persistenceMutex.withLock {
                appSettingsStoreRepository.saveWhiteList(_whiteListState.value)
            }
        }
    }

    /**
     * 切换单个应用的白名单状态。
     *
     * @param packageName 应用包名
     */
    fun toggleWhiteListPackage(packageName: String) {
        val packages = _whiteListState.value
        updateWhiteListPackages(
            if (packages.contains(packageName)) packages - packageName else packages + packageName,
        )
    }

    /**
     * 更新应用列表排序方式。
     *
     * @param value 排序方式索引
     */
    fun updateAppSortOption(value: Int) = update { it.copy(appSortOption = value) }

    /**
     * 更新应用列表分组筛选。
     *
     * @param value 分组筛选标记值
     */
    fun updateAppGroupFlags(value: Int) = update { it.copy(appGroupFlags = value) }

    /**
     * 更新应用列表白名单筛选开关。
     *
     * @param value 是否只显示白名单应用
     */
    fun updateShowWhiteListOnly(value: Boolean) = update { it.copy(showWhiteListOnly = value) }

    /**
     * 更新应用规则组配置页排序方式。
     *
     * @param value 排序方式索引
     */
    fun updateAppRuleSort(value: Int) = update { it.copy(appRuleSort = value.coerceAtLeast(0)) }

    /**
     * 更新应用规则组配置页是否显示未启用项。
     *
     * @param value 是否显示未启用的规则组
     */
    fun updateShowDisabledRule(value: Boolean) = update { it.copy(showDisabledRule = value) }

    /**
     * 原子更新内存状态并持久化最新快照
     *
     * @param transform 状态转换函数
    */
    private fun update(transform: (AppSettingsUiState) -> AppSettingsUiState) {
        _uiState.update(transform)
        applicationScope.launch {
            persistenceMutex.withLock {
                appSettingsStoreRepository.saveSettings(_uiState.value)
            }
        }
    }
}
