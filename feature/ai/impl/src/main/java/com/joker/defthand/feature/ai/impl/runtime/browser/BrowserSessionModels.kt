package com.joker.defthand.feature.ai.impl.runtime.browser

import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/** 共享 Agent 浏览器工具名。 */
internal const val AGENT_BROWSER_TOOL_NAME = "browser_use"

/**
 * 浏览器会话快照。
 *
 * 供浏览器页面渲染地址栏与状态提示；工具执行侧不依赖该类型。
 *
 * 快照只描述页面内容与可导航能力，不描述视图是否挂载：WebView 宿主的挂载状态由页面组合决定，
 * 与这里任何字段无关，因此挂载与解绑不会因为快照变化而互相触发。
 *
 * @param available 是否存在已加载的页面，仅用于切换空态遮罩
 * @param url 当前地址
 * @param host 当前主机名，地址栏非编辑态只显示该值
 * @param title 页面标题
 * @param isLoading 是否正在加载
 * @param progress 加载进度，0 到 100
 * @param canGoBack 是否可后退
 * @param canGoForward 是否可前进
 * @param error 最近一次错误说明
 * @author Joker.X
 */
internal data class BrowserSnapshot(
    val available: Boolean = false,
    val url: String = "",
    val host: String = "",
    val title: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val error: String? = null,
)

/**
 * 浏览器工具结果。
 *
 * payload 是回填给模型的 JSON 结构，images 是截图等视觉附件。
 *
 * @param payload 结果载荷
 * @param images 图片附件
 * @author Joker.X
 */
internal data class BrowserToolResult(
    val payload: JsonObject,
    val images: List<ModelImage> = emptyList(),
)

/**
 * 浏览器工具动作请求。
 *
 * 参数由工具执行器从 JSON Schema 解码后传入，运行时不再直接接触模型原始参数。
 *
 * @param action 动作名
 * @param query search 关键词
 * @param url navigate 地址
 * @param selector CSS selector
 * @param text type 写入文本
 * @param submit type 后是否提交表单
 * @param coordinateX 视口 X 坐标
 * @param coordinateY 视口 Y 坐标
 * @param amount scroll 像素量
 * @param direction scroll 方向
 * @param offset 文本起始偏移
 * @param maxChars 单次文本最大字符数
 * @param readImage 截图是否附给模型
 * @param timeoutMs 导航或等待超时毫秒数
 * @author Joker.X
 */
internal data class BrowserActionRequest(
    val action: String,
    val query: String? = null,
    val url: String? = null,
    val selector: String? = null,
    val text: String? = null,
    val submit: Boolean = false,
    val coordinateX: Int? = null,
    val coordinateY: Int? = null,
    val amount: Int? = null,
    val direction: String? = null,
    val offset: Int? = null,
    val maxChars: Int? = null,
    val readImage: Boolean = true,
    val timeoutMs: Long? = null,
)

/**
 * 导航加载结果。
 *
 * @param ok 是否成功
 * @param code 失败原因码
 * @param message 失败说明
 * @author Joker.X
 */
internal data class BrowserLoadOutcome(
    val ok: Boolean,
    val code: String,
    val message: String,
)

/**
 * 导航加载等待者。
 *
 * 页面在 onPageFinished 或加载失败时完成等待；等待超时返回 null，由调用方停止加载并给出超时失败。
 *
 * @author Joker.X
 */
internal class BrowserLoadWaiter {

    /** 完成闩锁。 */
    private val latch = CountDownLatch(1)

    /** 加载结果。 */
    @Volatile
    private var outcome: BrowserLoadOutcome? = null

    /**
     * 完成等待。
     *
     * @param value 加载结果
     * @author Joker.X
     */
    fun complete(value: BrowserLoadOutcome) {
        synchronized(this) {
            if (outcome == null) {
                outcome = value
                latch.countDown()
            }
        }
    }

    /**
     * 等待加载完成。
     *
     * @param timeoutMs 超时毫秒数
     * @return 加载结果，超时为 null
     * @author Joker.X
     */
    fun await(timeoutMs: Long): BrowserLoadOutcome? =
        if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) outcome else null
}
