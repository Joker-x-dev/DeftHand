package com.joker.defthand.core.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey

/**
 * 单个导航宿主的容器来源。只跟踪本次点击内的同步入栈，不持久化屏幕上的绘制位置。
 */
class ContainerTransitions {
    /** 当前点击的来源，入栈时消费一次。 */
    private var activeSource: String? = null

    /** 栈变更后，异步回调不能再复用旧页面的来源。 */
    private var revision = 0L

    /** 栈位置区分相同的业务路由，弹栈时同步丢弃。 */
    private val sources = mutableMapOf<Int, String>()

    /**
     * 在点击回调内提供来源，弹窗、取消或异常均不会影响下一次导航。
     * @param key 来源容器标识
     * @param action 原始点击行为
     */
    fun dispatch(key: String, action: () -> Unit) {
        // 目标页尚未返回时忽略同一入口的连续点击。
        if (key in sources.values) return
        val previous = activeSource
        activeSource = key
        try {
            action()
        } finally {
            activeSource = previous
        }
    }

    /**
     * 仅在等待按压反馈期间导航栈未改变时执行点击。
     * @param key 来源容器标识
     * @param action 原始点击行为
     * @return 绑定当前栈版本的导航回调
     */
    fun pendingDispatch(key: String, action: () -> Unit): () -> Unit {
        val version = revision
        return { if (version == revision) dispatch(key, action) }
    }

    /** 目标被拦截时清除当前来源。 */
    internal fun discardSource() {
        activeSource = null
    }

    /**
     * 仅为显式传入的异步结果回调保留来源，避免保存或授权期间污染其他点击。
     * @param action 保存或授权完成后的原始回调
     * @return 与触发页对应的回调
     */
    internal fun <T> preserve(action: (T) -> Unit): (T) -> Unit {
        val source = activeSource ?: return action
        val version = revision
        return { value ->
            if (version == revision) dispatch(source) { action(value) } else action(value)
        }
    }

    /**
     * 将来源绑定到新增条目，替换栈时不保留旧页面的展开位置。
     * @param index 新页面在栈中的位置
     * @param singlePush 是否为普通单页入栈
     */
    internal fun push(index: Int, singlePush: Boolean) {
        trim(index)
        val source = activeSource
        activeSource = null
        if (singlePush && source != null && index > 0) sources[index] = source
    }

    /**
     * 清理已弹出页面的来源。
     * @param size 剩余栈深度
     */
    internal fun trim(size: Int) {
        revision++
        sources.keys.removeAll { it >= size }
    }

    /**
     * 构建显示层条目，业务回退栈仍只保存原始 NavKey。
     * @param index 栈下标
     * @param route 原始业务路由
     * @return 带来源的显示条目
     */
    fun page(index: Int, route: NavKey): ContainerPage = ContainerPage(route, sources[index])
}

/**
 * 显示层的路由与来源，沿用原条目的状态和 ViewModel 标识。
 * @property route 业务路由
 * @property source 本次入栈来源
 */
data class ContainerPage internal constructor(val route: NavKey, val source: String?) {
    /**
     * 优先使用 Graph 显式配置的转场，普通入口不附加元数据。
     * @param entry 原始条目
     * @return 交给显示宿主的条目
     */
    fun decorate(entry: NavEntry<NavKey>): NavEntry<ContainerPage> {
        val metadata = if (source == null) {
            entry.metadata
        } else {
            val transform = AppPageTransition.ContainerTransform.metadata(source)
            // 保留业务元数据，已声明独立转场或来源的页面不混入容器配置。
            if (transform.keys.any(entry.metadata::containsKey)) entry.metadata else entry.metadata + transform
        }
        return NavEntry(this, entry.contentKey, metadata) { entry.Content() }
    }
}

/** 宿主作用域内的点击来源，独立预览不依赖导航环境。 */
val LocalContainerTransitions = staticCompositionLocalOf<ContainerTransitions?> { null }

/**
 * 为先校验或保存再导航的回调保留点击来源，无宿主时沿用原始行为。
 * @param action 结果处理回调
 * @return 可在业务操作完成后调用的回调
 */
fun <T> preserveContainerSource(action: (T) -> Unit): (T) -> Unit =
    NavigationService.navigator?.containerTransitions?.preserve(action) ?: action
