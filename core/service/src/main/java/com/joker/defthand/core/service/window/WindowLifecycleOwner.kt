package com.joker.defthand.core.service.window

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner

/**
 * 悬浮窗 Compose 内容的生命周期宿主。
 *
 * [android.app.Service] 不是 [LifecycleOwner]，而 `ComposeView` 需要同时提供
 * `ViewTreeLifecycleOwner` 与 `ViewTreeSavedStateRegistryOwner`，因此以本类补齐两者。
 *
 * @author Joker.X
 */
class WindowLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)

    private val savedStateController = SavedStateRegistryController.create(this)

    /** 悬浮窗内容使用的生命周期。 */
    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    /** 悬浮窗内容使用的已保存状态注册表。 */
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    /**
     * 进入可组合状态，复用一个始终 RESUMED 的生命周期。
     *
     * @author Joker.X
     */
    fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    /**
     * 销毁生命周期，触发 Compose 内容释放。
     *
     * @author Joker.X
     */
    fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
    }
}
