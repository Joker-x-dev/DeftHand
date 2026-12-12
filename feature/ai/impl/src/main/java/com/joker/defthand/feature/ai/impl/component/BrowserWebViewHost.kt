package com.joker.defthand.feature.ai.impl.component

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.joker.defthand.feature.ai.impl.runtime.browser.AgentBrowserSession
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 浏览器 WebView 宿主。
 *
 * 把共享会话的 WebView 挂到 Compose 容器。宿主在页面组合期间只创建一次，容器也就只登记一次；
 * 页面首次导航时才创建的 WebView 会直接挂进这个容器，因此不存在「先渲染页面再换容器」的重新挂载。
 * 页面离开时解绑但不销毁 WebView：Agent 仍在执行的动作与页面状态都会保留，重新进入可以继续查看。
 * 解绑不会写入页面快照，避免挂载状态反过来改变宿主的挂载条件。
 *
 * 空态由 [visible] 控制：宿主仍在组合中，只把原生 View 置为不参与绘制，
 * 让空态说明绘制出来，而不是把 WebView 从组合里移走。
 *
 * @param session 共享浏览器会话
 * @param modifier 修饰符
 * @param visible 宿主画面是否可见；不可见时保留 WebView 与页面状态
 * @author Joker.X
 */
@Composable
internal fun BrowserWebViewHost(
    session: AgentBrowserSession,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    val backgroundColor = COUITheme.colorScheme.surface.toArgb()
    AndroidView(
        factory = { context ->
            FrameLayout(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(backgroundColor)
                session.attach(this, context)
            }
        },
        onRelease = { container -> session.detach(container) },
        update = { view ->
            view.setBackgroundColor(backgroundColor)
            // 只切换可见性：不重建、不重新加载，页面状态原样保留。
            view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        },
        modifier = modifier.fillMaxSize(),
    )
}
