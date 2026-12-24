package com.joker.defthand.feature.rule.api.state

import com.joker.defthand.core.service.window.WindowPositionStore
import com.joker.defthand.feature.rule.api.repository.RuleSettingsRepository
import com.joker.defthand.feature.rule.api.model.RuleSettings
import com.joker.defthand.core.foundation.scope.appScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.joker.defthand.feature.rule.api.state.RuleSettingsState

/**
 * 规则设置状态
 *
 * 设置项与全局计数以只读 [StateFlow] 暴露，供页面与服务同步读取；读写通过 [RuleSettingsRepository]
 * 完成，本对象不感知具体存储实现。
 *
 * 规则引擎与无障碍服务由系统创建、无法通过 Hilt 注入，且需在事件回调中同步读取设置，
 * 因此本状态以进程级单例提供全局访问入口：`Application` 启动时绑定仓库并恢复持久化数据。
 *
 * @author Joker.X
 */
object RuleSettingsState {

    private lateinit var repository: RuleSettingsRepository

    /** 串行写入最新设置，防止旧快照覆盖已关闭的规则总开关。 */
    private val settingsWriteMutex = Mutex()

    private val _storeFlow = MutableStateFlow(RuleSettings())

    /** 当前规则设置。 */
    val storeFlow: StateFlow<RuleSettings> = _storeFlow

    private val _actionCountFlow = MutableStateFlow(0L)

    /** 累计触发次数，用于首页统计。 */
    val actionCountFlow: StateFlow<Long> = _actionCountFlow

    private val _blockMatchAppListFlow = MutableStateFlow<Set<String>>(emptySet())

    /** 按应用屏蔽匹配的包名集合。 */
    val blockMatchAppListFlow: StateFlow<Set<String>> = _blockMatchAppListFlow

    private val _blockA11yAppListFlow = MutableStateFlow<Set<String>>(emptySet())

    /** 独立屏蔽无障碍的包名集合，仅在屏蔽列表不跟随匹配列表时生效。 */
    val blockA11yAppListFlow: StateFlow<Set<String>> = _blockA11yAppListFlow

    private val _disabledPageListFlow = MutableStateFlow<Set<String>>(emptySet())

    /** 按页面禁用规则的页面键集合，键格式见 [disabledPageKey]。 */
    val disabledPageListFlow: StateFlow<Set<String>> = _disabledPageListFlow

    private val _a11yScopeAppListFlow = MutableStateFlow<Set<String>>(emptySet())

    /** 局部无障碍生效的包名集合。 */
    val a11yScopeAppListFlow: StateFlow<Set<String>> = _a11yScopeAppListFlow

    /** 实际生效的按应用屏蔽集合。 */
    val actualBlockA11yAppList: Set<String>
        get() = if (_storeFlow.value.blockA11yAppListFollowMatch) {
            _blockMatchAppListFlow.value
        } else {
            // 跟随开关关闭时使用独立列表，与匹配屏蔽互不影响
            _blockA11yAppListFlow.value
        }

    /** 实际生效的局部无障碍集合，仅自动化通道下生效。 */
    val actualA11yScopeAppList: Set<String>
        get() = if (_storeFlow.value.useAutomation) _a11yScopeAppListFlow.value else emptySet()

    /**
     * 绑定规则设置仓库。
     *
     * 由 `Application` 在启动时调用一次，注入 Hilt 提供的仓库实现。
     *
     * @param repository 规则设置仓库
     * @author Joker.X
     */
    fun bind(repository: RuleSettingsRepository) {
        this.repository = repository
    }

    /**
     * 从本地存储恢复设置与各项集合。
     *
     * @author Joker.X
     */
    fun initialize() {
        // 悬浮窗位置与规则设置同库存放，注册给不感知设置存储的悬浮窗基类读取
        WindowPositionStore.register(object : WindowPositionStore.Provider {
            override fun read(key: String): List<Int>? = overlayPosition(key)

            override fun write(key: String, x: Int, y: Int) = updateOverlayPosition(key, x, y)
        })
        appScope.launch {
            repository.getSettings()?.let { _storeFlow.value = it }
        }
        appScope.launch {
            _actionCountFlow.value = repository.getActionCount()
        }
        appScope.launch {
            _blockMatchAppListFlow.value = repository.getBlockMatchAppList()
        }
        appScope.launch {
            _blockA11yAppListFlow.value = repository.getBlockA11yAppList()
        }
        appScope.launch {
            _a11yScopeAppListFlow.value = repository.getA11yScopeAppList()
        }
        appScope.launch {
            _disabledPageListFlow.value = repository.getDisabledPageList()
        }
    }

    /**
     * 更新设置并持久化。
     *
     * @param transform 设置变换
     * @author Joker.X
     */
    fun updateSettings(transform: (RuleSettings) -> RuleSettings) {
        _storeFlow.update(transform)
        appScope.launch {
            settingsWriteMutex.withLock { repository.saveSettings(_storeFlow.value) }
        }
    }

    /**
     * 更新执行通道，切换后需要重新按新通道启动服务。
     *
     * @param value 执行通道取值
     * @author Joker.X
     */
    fun updateAutomatorMode(value: Int) {
        updateSettings { it.withAutomatorEnabled(false).copy(automatorMode = value) }
    }

    /**
     * 更新规则服务开关，取值与当前一致时不写入。
     *
     * @param value 是否启用规则服务
     * @author Joker.X
     */
    fun updateEnableAutomator(value: Boolean) {
        if (value == _storeFlow.value.enableAutomator) return
        updateSettings { it.withAutomatorEnabled(value) }
    }

    /**
     * 切换触发提示开关。
     *
     * @author Joker.X
     */
    fun toggleActionToastEnabled() {
        updateSettings { it.copy(actionToastEnabled = !it.actionToastEnabled) }
    }

    /**
     * 更新触发提示文案模板。
     *
     * @param text 文案模板
     * @author Joker.X
     */
    fun updateActionToastText(text: String) {
        updateSettings { it.copy(actionToastText = text) }
    }

    /**
     * 切换局部无障碍白名单中的某个应用。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun toggleA11yScopeApp(appId: String) {
        _a11yScopeAppListFlow.update { current ->
            val next = if (current.contains(appId)) current - appId else current + appId
            appScope.launch { repository.saveA11yScopeAppList(next) }
            next
        }
    }

    /**
     * 切换规则服务开关。
     *
     * @author Joker.X
     */
    fun toggleEnableAutomator() {
        updateSettings { it.withAutomatorEnabled(!it.enableAutomator) }
    }

    /**
     * 累加触发次数。
     *
     * @author Joker.X
     */
    fun incrementActionCount() {
        val next = _actionCountFlow.value + 1
        _actionCountFlow.value = next
        appScope.launch { repository.saveActionCount(next) }
    }

    /**
     * 判断应用是否被屏蔽匹配。
     *
     * @param appId 应用包名
     * @return 被屏蔽时返回 true
     * @author Joker.X
     */
    fun checkAppBlockMatch(appId: String): Boolean {
        if (_blockMatchAppListFlow.value.contains(appId)) return true
        if (_storeFlow.value.enableBlockA11yAppList) {
            return actualBlockA11yAppList.contains(appId)
        }
        return false
    }

    /**
     * 切换应用的匹配屏蔽状态。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun toggleBlockMatchApp(appId: String) {
        _blockMatchAppListFlow.update { current ->
            val next = if (current.contains(appId)) current - appId else current + appId
            appScope.launch { repository.saveBlockMatchAppList(next) }
            next
        }
    }

    /**
     * 切换「局部关闭」开关。
     *
     * 开启后白名单内应用暂停规则匹配与节点读取，无障碍服务保持连接，用于缓解界面异常与掉帧。
     *
     * @author Joker.X
     */
    fun toggleEnableBlockA11yAppList() {
        updateSettings { it.copy(enableBlockA11yAppList = !it.enableBlockA11yAppList) }
    }

    /**
     * 切换屏蔽列表是否跟随匹配屏蔽列表。
     *
     * @author Joker.X
     */
    fun toggleBlockA11yAppListFollowMatch() {
        updateSettings { it.copy(blockA11yAppListFollowMatch = !it.blockA11yAppListFollowMatch) }
    }

    /**
     * 切换使用 Root 前是否二次确认。
     *
     * @author Joker.X
     */
    fun toggleRootConfirmRequired() {
        updateSettings { it.copy(rootConfirmRequired = !it.rootConfirmRequired) }
    }

    /**
     * 切换常驻状态通知开关。
     *
     * @author Joker.X
     */
    fun toggleStatusNotification() {
        updateSettings { it.copy(enableStatusService = !it.enableStatusService) }
    }

    /**
     * 切换快照按钮开关。
     *
     * @author Joker.X
     */
    fun toggleSnapshotButton() {
        updateSettings { it.copy(enableSnapshotButton = !it.enableSnapshotButton) }
    }

    /**
     * 切换音量快照开关。
     *
     * @author Joker.X
     */
    fun toggleCaptureVolumeChange() {
        updateSettings { it.copy(captureVolumeChange = !it.captureVolumeChange) }
    }

    /**
     * 切换截屏快照开关。
     *
     * @author Joker.X
     */
    fun toggleCaptureScreenshot() {
        updateSettings { it.copy(captureScreenshot = !it.captureScreenshot) }
    }

    /**
     * 切换快照截图隐藏状态栏开关。
     *
     * @author Joker.X
     */
    fun toggleHideSnapshotStatusBar() {
        updateSettings { it.copy(hideSnapshotStatusBar = !it.hideSnapshotStatusBar) }
    }

    /**
     * 切换保存提示开关。
     *
     * @author Joker.X
     */
    fun toggleSnapshotToast() {
        updateSettings { it.copy(snapshotToast = !it.snapshotToast) }
    }

    /**
     * 切换快照自动保存至下载开关。
     *
     * @author Joker.X
     */
    fun toggleAutoExportSnapshot() {
        updateSettings { it.copy(autoExportSnapshot = !it.autoExportSnapshot) }
    }

    /**
     * 更新截屏快照触发配置。
     *
     * @param appId 目标应用包名
     * @param selector 特征事件选择器表达式
     * @author Joker.X
     */
    fun updateScreenshotTrigger(appId: String, selector: String) {
        updateSettings {
            it.copy(screenshotTargetAppId = appId, screenshotEventSelector = selector)
        }
    }

    /**
     * 切换界面服务开关。
     *
     * @author Joker.X
     */
    fun toggleActivityService() {
        updateSettings { it.copy(enableActivityService = !it.enableActivityService) }
    }

    /**
     * 切换事件服务开关。
     *
     * @author Joker.X
     */
    fun toggleEventService() {
        updateSettings { it.copy(enableEventService = !it.enableEventService) }
    }

    /**
     * 切换悬浮窗追踪开关。
     *
     * @author Joker.X
     */
    fun toggleTrackService() {
        updateSettings { it.copy(enableTrackService = !it.enableTrackService) }
    }

    /**
     * 读取指定悬浮窗的持久化位置。
     *
     * @param key 悬浮窗标识
     * @return 位置坐标，未记录时返回空
     * @author Joker.X
     */
    fun overlayPosition(key: String): List<Int>? =
        _storeFlow.value.overlayPositionMap[key]?.takeIf { it.size >= 2 }

    /**
     * 记录指定悬浮窗的位置。
     *
     * @param key 悬浮窗标识
     * @param x 横向坐标
     * @param y 纵向坐标
     * @author Joker.X
     */
    fun updateOverlayPosition(key: String, x: Int, y: Int) {
        val current = _storeFlow.value.overlayPositionMap[key]
        if (current != null && current.size >= 2 && current[0] == x && current[1] == y) return
        updateSettings {
            it.copy(overlayPositionMap = it.overlayPositionMap + (key to listOf(x, y)))
        }
    }

    /**
     * 切换订阅自动更新开关。
     *
     * @author Joker.X
     */
    fun toggleSubsAutoUpdate() {
        updateSettings { it.copy(enableSubsAutoUpdate = !it.enableSubsAutoUpdate) }
    }

    /**
     * 切换界面切换日志开关。
     *
     * @author Joker.X
     */
    fun toggleEnableActivityLog() {
        updateSettings { it.copy(enableActivityLog = !it.enableActivityLog) }
    }

    /**
     * 切换无障碍事件日志开关。
     *
     * @author Joker.X
     */
    fun toggleA11yEventLog() {
        updateSettings { it.copy(enableA11yEventLog = !it.enableA11yEventLog) }
    }

    /**
     * 更新常驻通知标题，空字符串表示使用应用名称。
     *
     * @param text 通知标题
     * @author Joker.X
     */
    fun updateStatusNotifTitle(text: String) {
        updateSettings { it.copy(statusNotifTitle = text) }
    }

    /**
     * 更新常驻通知内容，空字符串表示展示运行状态。
     *
     * @param text 通知内容
     * @author Joker.X
     */
    fun updateStatusNotifText(text: String) {
        updateSettings { it.copy(statusNotifText = text) }
    }

    /**
     * 切换应用的独立屏蔽无障碍状态。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun toggleBlockA11yApp(appId: String) {
        _blockA11yAppListFlow.update { current ->
            val next = if (current.contains(appId)) current - appId else current + appId
            appScope.launch { repository.saveBlockA11yAppList(next) }
            next
        }
    }

    /**
     * 判断指定页面是否被禁用规则。
     *
     * @param appId 应用包名
     * @param activityId 界面类名，为空时不参与页面禁用判定
     * @return 被禁用时返回 true
     * @author Joker.X
     */
    fun checkPageDisabled(appId: String, activityId: String?): Boolean {
        if (activityId.isNullOrEmpty()) return false
        return _disabledPageListFlow.value.contains(disabledPageKey(appId, activityId))
    }

    /**
     * 切换指定页面的规则禁用状态。
     *
     * @param appId 应用包名
     * @param activityId 界面类名
     * @author Joker.X
     */
    fun toggleDisabledPage(appId: String, activityId: String) {
        val key = disabledPageKey(appId, activityId)
        _disabledPageListFlow.update { current ->
            val next = if (current.contains(key)) current - key else current + key
            appScope.launch { repository.saveDisabledPageList(next) }
            next
        }
    }
}

/**
 * 页面禁用键的分隔符。
 *
 * 应用包名与界面类名都不含该字符，拼接后可无损还原。
 *
 * @author Joker.X
 */
private const val DISABLED_PAGE_SEPARATOR = "|"

/**
 * 拼接页面禁用键。
 *
 * @param appId 应用包名
 * @param activityId 界面类名
 * @return 页面禁用键
 * @author Joker.X
 */
fun disabledPageKey(appId: String, activityId: String): String =
    "$appId$DISABLED_PAGE_SEPARATOR$activityId"

/**
 * 还原页面禁用键。
 *
 * @param key 页面禁用键
 * @return 应用包名与界面类名，键非法时返回 null
 * @author Joker.X
 */
fun parseDisabledPageKey(key: String): Pair<String, String>? {
    val index = key.indexOf(DISABLED_PAGE_SEPARATOR)
    if (index <= 0 || index >= key.length - 1) return null
    return key.substring(0, index) to key.substring(index + 1)
}
