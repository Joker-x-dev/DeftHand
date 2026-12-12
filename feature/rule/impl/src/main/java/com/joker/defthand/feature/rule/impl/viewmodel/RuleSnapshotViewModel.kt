package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.foundation.util.log.AppLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 快照审查页面 ViewModel
 *
 * 采集当前页面节点树与截图并落库，列表展示历史快照；快照来自 Room，数据变化自动刷新，
 * 因此复用数据库列表基类处理加载中、空数据与错误状态。采集失败时给出提示。
 *
 * @param repository 快照仓库
 * @author Joker.X
 */
@HiltViewModel
class RuleSnapshotViewModel @Inject constructor(
    private val repository: RuleSnapshotRepository,
) : BaseDbListViewModel<RuleSnapshotRow>() {

    /** 采集进行中可变状态源。 */
    private val _capturing = MutableStateFlow(false)

    /** 采集是否进行中，用于禁用采集入口。 */
    val capturing: StateFlow<Boolean> = _capturing.asStateFlow()

    /** 采集前等待时长，单位为毫秒。 */
    private val captureDelayMillis = CAPTURE_DELAY_SECONDS * 1000L

    init {
        initLoad()
    }

    /**
     * 提供快照列表查询。
     *
     * @return 快照 Flow，按时间倒序
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<RuleSnapshotRow>> = repository.observeSnapshots()

    /**
     * 采集当前页面快照。
     *
     * 采集按钮在本应用内，直接采集只会拿到本应用页面，因此先等待用户切换到目标应用，
     * 再读取无障碍服务当前活动窗口。
     *
     * @author Joker.X
     */
    fun onCapture() {
        if (_capturing.value) return
        _capturing.value = true
        viewModelScope.launch {
            delay(captureDelayMillis)
            val success = runCatching { repository.capture() }
                .onFailure { AppLogger.d("采集快照失败", it) }
                .getOrDefault(false)
            if (!success) {
                AppSnackbar.show(RuleRes.string.rule_snapshot_capture_failed)
            }
            _capturing.value = false
        }
    }

    /**
     * 删除指定快照。
     *
     * @param id 快照主键
     * @author Joker.X
     */
    fun onDelete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    /**
     * 清空全部快照。
     *
     * @author Joker.X
     */
    fun onClearAll() {
        viewModelScope.launch { repository.clearAll() }
    }

    /**
     * 打开快照详情。
     *
     * @param id 快照主键
     * @author Joker.X
     */
    fun onOpenSnapshot(id: Long) {
        RuleNavigator.toRuleSnapshotDetail(id)
    }

    companion object {
        /** 采集前的等待时长，供用户切换到目标应用。 */
        const val CAPTURE_DELAY_SECONDS = 3
    }
}
