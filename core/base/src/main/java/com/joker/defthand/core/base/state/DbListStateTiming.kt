package com.joker.defthand.core.base.state

import com.joker.defthand.core.foundation.util.time.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 数据库列表缺省状态时序。
 *
 * `BaseDbListViewModel` 保证首次加载一定先展示一段最短时长的加载态，再切换到成功或空数据，
 * 避免数据已在内存中时「加载态只存在一帧」造成缺省页闪烁（`BaseDbListView` 的状态切换带
 * 交叉淡入淡出，瞬间翻转会让两个状态同时可见）。
 *
 * 无法继承 `BaseDbListViewModel` 的页面（状态不是单一列表，例如按分节聚合的规则组页、
 * 按标签页展示的订阅详情）通过 [DbListStateHolder] 补齐同一套时序。
 *
 * 关键约束：**时序状态必须由 ViewModel 持有**。分页容器回收标签页、导航跳转再返回都会让
 * 界面离开并重新进入组合，时序状态若放在可重启的数据流或页面级 `remember` 中，
 * 返回页面就会再次进入加载态；[DbListStateHolder] 在 ViewModel 中创建并常驻，
 * 首次加载只解析一次，界面反复订阅只读到最后一次的状态。
 *
 * @author Joker.X
 */

/** 首次加载最短展示时长，与 `BaseDbListViewModel` 保持一致。 */
const val DB_LIST_MIN_LOADING_MILLIS = 320L

/**
 * 数据库列表状态持有者。
 *
 * 在 ViewModel 中创建并常驻，`bind` 只订阅一次「已加载 + 有内容」信号；
 * 首次解析前保持加载态并补足最短展示时长，之后随数据变化直接切换成功或空数据。
 *
 * @param scope 驱动协程作用域，使用 `viewModelScope` 保证与 ViewModel 同生命周期
 * @param minLoadingMillis 首次加载最短展示时长
 * @author Joker.X
 */
class DbListStateHolder(
    private val scope: CoroutineScope,
    private val minLoadingMillis: Long = DB_LIST_MIN_LOADING_MILLIS,
) {

    private val _state = MutableStateFlow<BaseDbListUiState>(BaseDbListUiState.Loading)

    /** 对外暴露的列表缺省状态。 */
    val state: StateFlow<BaseDbListUiState> = _state.asStateFlow()

    /** 首次加载是否已解析完成，避免界面重新订阅时重复进入加载态。 */
    private var resolvedOnce = false

    /** 加载开始时间，用于计算首次加载的最短展示时长。 */
    private val startTime = System.currentTimeMillis()

    /**
     * 订阅「是否加载完成 + 是否有内容」信号并驱动列表状态。
     *
     * @param signal 首个值为是否加载完成，第二个值为过滤后是否有内容
     * @author Joker.X
     */
    fun bind(signal: Flow<Pair<Boolean, Boolean>>) {
        scope.launch {
            signal.collect { (loaded, hasItems) ->
                // 数据未就绪时保持加载态，避免提前给出空数据
                if (!loaded) return@collect
                if (!resolvedOnce) {
                    resolvedOnce = true
                    val remaining = TimeUtils.calculateRemainingDuration(startTime, minLoadingMillis)
                    if (remaining > 0) delay(remaining)
                }
                _state.value = if (hasItems) BaseDbListUiState.Success else BaseDbListUiState.Empty
            }
        }
    }
}
