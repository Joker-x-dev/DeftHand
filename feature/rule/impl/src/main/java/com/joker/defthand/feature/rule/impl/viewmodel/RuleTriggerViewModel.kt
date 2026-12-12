package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.feature.rule.api.model.TriggerRecordRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * 触发记录页面 ViewModel
 *
 * 记录只保存定位信息，名称由仓库在展示时解析，因此订阅更新后旧记录不会显示过期文案。
 * 记录来自 Room，数据变化自动刷新，复用数据库列表基类处理加载中、空数据与错误状态。
 *
 * @param logRepository 规则记录仓库
 * @author Joker.X
 */
@HiltViewModel
class RuleTriggerViewModel @Inject constructor(
    private val logRepository: RuleLogRepository,
) : BaseDbListViewModel<TriggerRecordRow>() {

    init {
        initLoad()
    }

    /**
     * 提供触发记录查询。
     *
     * @return 触发记录 Flow，按时间倒序
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<TriggerRecordRow>> =
        logRepository.observeTriggerRecords()

    /**
     * 清空全部触发记录。
     *
     * @author Joker.X
     */
    fun onClearAll() {
        viewModelScope.launch {
            logRepository.clearTriggerRecords()
        }
    }
}
