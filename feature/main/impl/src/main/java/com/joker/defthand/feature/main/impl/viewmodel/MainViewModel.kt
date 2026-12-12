package com.joker.defthand.feature.main.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.launch.api.repository.LaunchStoreRepository
import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.navigation.NavigationService
import com.joker.defthand.feature.launch.api.navigation.LaunchNavigator
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.core.state.AppSettingsUiState
import com.joker.defthand.feature.user.api.state.UserState
import com.joker.defthand.feature.main.api.model.WorkspaceMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 首页 ViewModel。
 *
 * 首页容器独占的状态全部收敛在这里：当前工作模式、侧边栏展开态与侧边栏搜索输入。
 * 三者都只服务于首页骨架，不需要跨功能域共享，也不需要持久化；模式页面读取这些状态并回调变更，
 * 由首页统一决定渲染哪一个模式页面、是否展开侧边栏。
 *
 * @param appSettingsState 应用设置共享状态
 * @param launchStoreRepository 启动流程本地存储仓库，用于判断引导页是否需要展示
 * @param userState 全局用户状态
 * @author Joker.X
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val appSettingsState: AppSettingsState,
    private val launchStoreRepository: LaunchStoreRepository,
    userState: UserState,
) : BaseViewModel() {

    init {
        openGuideOnFirstLaunch()
    }

    /** 应用设置只读状态。 */
    val settings: StateFlow<AppSettingsUiState> = appSettingsState.uiState

    /** 当前用户资料，来源为全局用户状态，未登录时为 null。 */
    val userInfo: StateFlow<User?> = userState.userInfo

    private val _mode = MutableStateFlow(WorkspaceMode.AI)

    /** 当前工作模式，驱动首页容器渲染哪一个模式页面。 */
    val mode: StateFlow<WorkspaceMode> = _mode.asStateFlow()

    private val _sidebarOpen = MutableStateFlow(false)

    /** 侧边栏是否展开。 */
    val sidebarOpen: StateFlow<Boolean> = _sidebarOpen.asStateFlow()

    private val _sidebarSearching = MutableStateFlow(false)

    /** 侧边栏搜索输入态是否展开，只在 AI 模式下可切换。 */
    val sidebarSearching: StateFlow<Boolean> = _sidebarSearching.asStateFlow()

    private val _sidebarKeyword = MutableStateFlow("")

    /** 侧边栏搜索关键词，用于过滤 AI 会话条目。 */
    val sidebarKeyword: StateFlow<String> = _sidebarKeyword.asStateFlow()

    /**
     * 首次进入首页时展示引导页。
     *
     * 引导页以压栈方式打开，关闭后回到首页，因此这里只负责判断与跳转，
     * 已展示标记由引导页关闭时写回。
     *
     * @author Joker.X
     */
    private fun openGuideOnFirstLaunch() {
        viewModelScope.launch {
            if (launchStoreRepository.isGuideShown()) return@launch
            // MainViewModel 在 NavDisplay 组合期间创建，导航服务要到 AppNavHost 的
            // DisposableEffect 才绑定；这里等待绑定状态，不能直接丢弃首帧机会。
            NavigationService.bound.first { it }
            LaunchNavigator.toGuide()
        }
    }

    /**
     * 切换工作模式。
     *
     * @param mode 目标模式
     * @author Joker.X
     */
    fun onModeSelected(mode: WorkspaceMode) {
        _mode.value = mode
    }

    /**
     * 更新侧边栏展开态。
     *
     * 手势拖动吸附、点击遮罩、选择模式与选择会话都经由此入口，
     * 保证首页与侧边栏读取到同一份状态。
     *
     * @param open 目标展开态
     * @author Joker.X
     */
    fun onSidebarOpenChange(open: Boolean) {
        _sidebarOpen.value = open
    }

    /**
     * 切换侧边栏搜索输入态；收起时清空关键词，避免下次展开仍带过滤条件。
     *
     * @author Joker.X
     */
    fun onSidebarSearchToggle() {
        if (_sidebarSearching.value) {
            _sidebarSearching.value = false
            _sidebarKeyword.value = ""
        } else {
            _sidebarSearching.value = true
        }
    }

    /**
     * 更新侧边栏搜索关键词。
     *
     * @param keyword 新关键词
     * @author Joker.X
     */
    fun onSidebarKeywordChange(keyword: String) {
        _sidebarKeyword.value = keyword
    }
}