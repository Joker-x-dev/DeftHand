package com.joker.defthand.feature.ai.impl.viewmodel

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.browser.AgentBrowserSession
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSessionRegistry
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSnapshot
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Agent 浏览器页 ViewModel。
 *
 * 页面不拥有会话：会话由 [BrowserSessionRegistry] 按会话键复用，同一对话内的 browser_use 工具
 * 与浏览器页面共用同一个 WebView，手动浏览使用独立的手动会话。
 * ViewModel 只转发导航、历史与数据清理操作，并把会话快照与动作占用状态暴露给页面。
 *
 * @param sessionKey 浏览器会话键，来自路由参数
 * @param context 应用上下文
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = BrowserViewModel.Factory::class)
internal class BrowserViewModel @AssistedInject constructor(
    @Assisted private val sessionKey: String,
    @param:ApplicationContext private val context: Context,
) : BaseViewModel() {

    /** 当前会话键对应的共享浏览器会话。 */
    internal val session: AgentBrowserSession =
        BrowserSessionRegistry.session(context, sessionKey)

    /** 页面快照，随 WebView 生命周期变化。 */
    val snapshot: StateFlow<BrowserSnapshot> = session.snapshot

    /** 用户动作进行中标记，用于忽略重复点击。 */
    private val _actionPending = MutableStateFlow(false)

    /** 对外暴露的动作用户占用状态。 */
    val actionPending: StateFlow<Boolean> = _actionPending.asStateFlow()

    /**
     * 导航到地址。
     *
     * @param url 已解析的 HTTP(S) 地址
     * @author Joker.X
     */
    fun navigate(url: String) = launchUserAction { session.navigateFromUser(url) }

    /** 返回上一页。 */
    fun goBack() = launchUserAction { session.goBackFromUser() }

    /** 前进到下一页。 */
    fun goForward() = launchUserAction { session.goForwardFromUser() }

    /** 刷新当前页面。 */
    fun reload() = launchUserAction { session.reloadFromUser() }

    /** 停止加载，允许越过动作占用立即生效。 */
    fun stop() = session.stopFromUser()

    /** 关闭页面：销毁 WebView 并清空快照，会话本身保留以便继续导航。 */
    fun closePage() = launchUserAction { session.resetPage() }

    /**
     * 清除所有会话的浏览数据。
     *
     * 清理覆盖所有对话共用同一个 WebView 数据目录的缓存、Cookie 与本地存储；
     * 清理期间动作占用保持为 true，避免与新导航交错。
     *
     * @author Joker.X
     */
    fun clearBrowsingData() {
        if (_actionPending.value) return
        _actionPending.value = true
        viewModelScope.launch {
            try {
                val result = BrowserSessionRegistry.clearSharedBrowsingData(context)
                AppSnackbar.show(
                    if (result.isSuccess) {
                        AiImplRes.string.ai_browser_clear_data_done
                    } else {
                        AiImplRes.string.ai_browser_clear_data_failed
                    },
                )
            } finally {
                _actionPending.value = false
            }
        }
    }

    /**
     * 执行一次用户动作。
     *
     * 动作进行中忽略新的点击，避免同一按钮被连续触发；失败只提示轻量消息，不改变页面状态。
     *
     * @param action 待执行的浏览器动作
     * @author Joker.X
     */
    private fun launchUserAction(action: suspend () -> Unit) {
        if (_actionPending.value) return
        _actionPending.value = true
        viewModelScope.launch {
            try {
                action()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                AppSnackbar.show(AiImplRes.string.ai_browser_user_action_failed)
            } finally {
                _actionPending.value = false
            }
        }
    }

    /**
     * 页面销毁时回收长时间空闲的会话。
     *
     * 只回收超过空闲阈值且未挂载的会话；刚使用过的页面与会话由工具侧继续复用。
     *
     * @author Joker.X
     */
    override fun onCleared() {
        BrowserSessionRegistry.releaseIdlePages()
    }

    /**
     * 浏览器页 ViewModel 工厂。
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {

        /**
         * 按会话键创建 ViewModel。
         *
         * @param sessionKey 浏览器会话键
         * @return 浏览器页 ViewModel
         * @author Joker.X
         */
        fun create(sessionKey: String): BrowserViewModel
    }
}
