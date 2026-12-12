package com.joker.defthand.core.base.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.foundation.util.time.TimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 数据库列表 ViewModel 基类
 *
 * 专门处理从本地数据库加载列表数据，不分页、无下拉刷新；Room `Flow` 自动响应数据变更，
 * 数据变化后直接刷新列表，不需要手动重新查询。首次发射统一走「加载中 → 成功/空」流程，
 * 并可为首次加载保留最短展示时长，避免闪烁。
 *
 * @param T 列表项数据类型
 * @author Joker.X
 */
abstract class BaseDbListViewModel<T : Any> : BaseViewModel() {

    /** 数据库查询 UI 状态。 */
    private val _uiState = MutableStateFlow<BaseDbListUiState>(BaseDbListUiState.Loading)

    /** 对外暴露的列表 UI 状态。 */
    val uiState: StateFlow<BaseDbListUiState> = _uiState.asStateFlow()

    /** 列表数据。 */
    protected val _listData = MutableStateFlow<List<T>>(emptyList())

    /** 对外暴露的列表数据。 */
    val listData: StateFlow<List<T>> = _listData.asStateFlow()

    /** 是否启用最短加载时长，子类可重写关闭。 */
    protected open val enableMinLoadingTime: Boolean = true

    /** 请求开始时间，用于计算最短加载时长（仅首次加载）。 */
    private var requestStartTime = 0L

    /** 是否首次数据发射，用于区分首次加载与数据库后续更新。 */
    private var isFirstEmission = true

    /** 当前加载协程，重试时先取消旧协程，避免同一查询被多个收集者重复处理。 */
    private var loadJob: Job? = null

    /**
     * 子类提供数据库查询的 Flow。
     *
     * @return 列表数据 Flow
     * @author Joker.X
     */
    protected abstract fun requestDbData(): Flow<List<T>>

    /** 在子类 `init` 块中调用以开始加载。 */
    protected fun initLoad() {
        loadData()
    }

    /** 加载数据库列表数据。 */
    protected fun loadData() {
        if (enableMinLoadingTime) {
            requestStartTime = System.currentTimeMillis()
        }
        _uiState.value = BaseDbListUiState.Loading
        isFirstEmission = true

        // 重试或重复调用时先取消上一次收集，避免两个收集者同时驱动同一份状态
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                requestDbData().collect { data -> handleSuccess(data) }
            } catch (e: CancellationException) {
                // 重试或离开页面时的主动取消不是加载失败，不能被当成错误状态
                throw e
            } catch (e: Exception) {
                handleError(e)
            }
        }
    }

    /**
     * 处理成功响应。
     *
     * 首次发射走加载流程（含最短加载时长），后续发射直接更新列表。
     *
     * @param data 数据库查询返回的列表数据
     * @author Joker.X
     */
    protected open suspend fun handleSuccess(data: List<T>) {
        if (isFirstEmission) {
            isFirstEmission = false
            if (enableMinLoadingTime) {
                val remaining = TimeUtils.calculateRemainingDuration(requestStartTime, MIN_LOADING_MILLIS)
                // 延时在收集协程内完成，重试取消旧协程时不会被过期的成功状态覆盖
                if (remaining > 0) delay(remaining)
            }
            setSuccessState(data)
        } else {
            // 数据库数据变更触发的后续发射，直接更新列表并同步空/非空状态
            _listData.value = data
            _uiState.value = when {
                data.isEmpty() -> BaseDbListUiState.Empty
                else -> BaseDbListUiState.Success
            }
        }
    }

    /**
     * 处理错误响应。
     *
     * 已有数据时保留成功状态，避免数据库偶发异常清空页面。
     *
     * @param exception 异常对象
     * @author Joker.X
     */
    protected open fun handleError(exception: Throwable?) {
        _uiState.value = if (_listData.value.isEmpty()) {
            BaseDbListUiState.Error
        } else {
            BaseDbListUiState.Success
        }
    }

    /** 重试请求。 */
    fun retryRequest() {
        _uiState.value = BaseDbListUiState.Loading
        loadData()
    }

    /**
     * 设置成功状态。
     *
     * @param newList 新的列表数据
     * @author Joker.X
     */
    private fun setSuccessState(newList: List<T>) {
        _listData.value = newList
        _uiState.value = if (newList.isEmpty()) {
            BaseDbListUiState.Empty
        } else {
            BaseDbListUiState.Success
        }
    }

    companion object {
        /** 首次加载最短展示时长，避免列表闪烁。 */
        private const val MIN_LOADING_MILLIS = 320L
    }
}
