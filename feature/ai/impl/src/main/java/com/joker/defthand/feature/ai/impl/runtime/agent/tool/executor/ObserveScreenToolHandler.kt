package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentScreenObservationContract
import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * observe_screen 工具参数。
 *
 * 字段名、默认值与取值范围与工具目录 Schema 一一对应：默认只返回 UI 节点、不附截图，
 * 节点数默认 60。越界的 [maxNodes] 由执行器裁剪，不导致整次观察失败。
 *
 * @param includeScreenshot 是否附加截图
 * @param includeUiTree 是否返回 UI 节点列表
 * @param maxNodes 节点数上限
 * @author Joker.X
 */
@Serializable
internal data class ObserveScreenArguments(
    @SerialName("include_screenshot")
    val includeScreenshot: Boolean = AgentScreenObservationContract.DEFAULT_INCLUDE_SCREENSHOT,
    @SerialName("include_ui_tree")
    val includeUiTree: Boolean = AgentScreenObservationContract.DEFAULT_INCLUDE_UI_TREE,
    @SerialName("max_nodes")
    val maxNodes: Int = AgentScreenObservationContract.DEFAULT_MAX_NODES,
)

/**
 * 屏幕观察工具执行器。
 *
 * 包装 `runtime/perception` 的感知编排：采集节点、OCR 文本与可选截图，把节点登记到观察快照仓库，
 * 并把结果整理为模型可直接定位的 JSON 载荷。节点编号与截图尺寸同时写入快照，后续 `tap_element`、
 * `scroll_element` 等节点工具按 `observation_id` 与 `index` 取用。
 *
 * 失败按原因区分：无障碍未连接、窗口不可读、采集失败、没有可用元素分别返回独立原因码，
 * 模型据此决定开启服务、请求截图还是改用坐标。截图只在显式请求时生成，且已经过缩放与 JPEG 压缩，
 * 不把整屏原图写入上下文；截图与界面文本不写入日志。
 *
 * @param source 屏幕观察数据来源
 * @param observations 观察快照仓库
 * @author Joker.X
 */
internal class ObserveScreenToolHandler(
    private val source: AgentScreenObservationSource,
    private val observations: AgentToolObservationStore,
) : AgentToolHandler<ObserveScreenArguments>(
    name = NAME,
    argumentsSerializer = ObserveScreenArguments.serializer(),
) {

    /**
     * 执行屏幕观察。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ObserveScreenArguments): AgentToolOutcome {
        if (!source.accessibilityConnected()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE,
                message = MESSAGE_ACCESSIBILITY_UNAVAILABLE,
            )
        }
        val maxNodes = AgentScreenObservationContract.clampMaxNodes(arguments.maxNodes)
        val request = AgentScreenObservationRequest(
            includeScreenshot = arguments.includeScreenshot,
            includeUiTree = arguments.includeUiTree,
            maxNodes = maxNodes,
        )
        return when (val capture = source.capture(request)) {
            AgentScreenCapture.AccessibilityUnavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE,
                message = MESSAGE_ACCESSIBILITY_UNAVAILABLE,
            )

            AgentScreenCapture.WindowUnreadable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACCESSIBILITY_PERMISSION_DENIED,
                message = MESSAGE_PERMISSION_DENIED,
            )

            AgentScreenCapture.CaptureFailed -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SCREEN_CAPTURE_FAILED,
                message = MESSAGE_CAPTURE_FAILED,
            )

            is AgentScreenCapture.Captured -> present(capture, arguments, maxNodes)
        }
    }

    /**
     * 登记观察快照并构造成功载荷。
     *
     * 每次观察都会替换快照：返回节点时写入新快照，不返回节点时清空旧快照，
     * 避免模型在新一次观察后继续使用旧 observation_id。
     *
     * @param capture 采集结果
     * @param arguments 工具参数
     * @param maxNodes 裁剪后的节点上限
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun present(
        capture: AgentScreenCapture.Captured,
        arguments: ObserveScreenArguments,
        maxNodes: Int,
    ): AgentToolOutcome {
        val nodes = if (arguments.includeUiTree) capture.nodes.take(maxNodes) else emptyList()
        val observation = if (arguments.includeUiTree && nodes.isNotEmpty()) {
            observations.record(
                nodes = nodes,
                screenshotSize = capture.screenshotSize,
                screenshot = capture.image,
                fingerprintNodes = capture.fingerprintNodes,
            )
        } else {
            observations.clear()
            null
        }
        // 节点与 OCR 文字、截图都没有时，观察结果对模型没有任何可用信息。
        if (!arguments.includeUiTree && capture.ocrText == null && capture.image == null) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.NO_SCREEN_ELEMENTS,
                message = MESSAGE_NO_ELEMENTS,
            )
        }
        if (arguments.includeUiTree && nodes.isEmpty() && capture.image == null) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.NO_SCREEN_ELEMENTS,
                message = MESSAGE_NO_ELEMENTS,
            )
        }
        return AgentToolOutcome.success(images = listOfNotNull(capture.image)) {
            observation?.let { current ->
                put("observation_id", current.id)
                put("observation_ttl_ms", AgentObservationFreshness.MAX_AGE_MILLIS)
                put("observation_note", NOTE_OBSERVATION)
            }
            put("package_name", capture.packageName)
            capture.screenSize?.let { size ->
                put(
                    "screen",
                    buildJsonObject {
                        put("width", size.width)
                        put("height", size.height)
                    },
                )
            }
            put("node_limit", if (arguments.includeUiTree) maxNodes else 0)
            put("node_count", nodes.size)
            put(
                "ui_tree_status",
                when {
                    !arguments.includeUiTree -> UI_TREE_NOT_REQUESTED
                    nodes.isEmpty() -> UI_TREE_EMPTY
                    else -> UI_TREE_OK
                },
            )
            put("ui_tree_truncated", arguments.includeUiTree && capture.truncated)
            put("coordinate_space", "screen")
            put("coordinate_note", NOTE_COORDINATE)
            if (arguments.includeUiTree) {
                put("ui_nodes", buildJsonArray { nodes.forEach { node -> add(node.toJson()) } })
            }
            capture.ocrText?.let { text -> put("ocr_text", text) }
            put("screenshot", screenshot(capture, arguments.includeScreenshot))
        }
    }

    /**
     * 构造截图描述。
     *
     * @param capture 采集结果
     * @param requested 是否请求截图
     * @return 截图描述
     * @author Joker.X
     */
    private fun screenshot(
        capture: AgentScreenCapture.Captured,
        requested: Boolean,
    ): JsonObject {
        val image = capture.image
        return buildJsonObject {
            put("attached", image != null)
            if (image != null) {
                put("mime_type", image.mimeType)
                put("bytes", image.bytes)
                image.width?.let { width -> put("width", width) }
                image.height?.let { height -> put("height", height) }
                put("note", NOTE_SCREENSHOT_ATTACHED)
            } else {
                put("note", if (requested) NOTE_SCREENSHOT_MISSING else NOTE_SCREENSHOT_NOT_REQUESTED)
            }
        }
    }

    /**
     * 把观察节点转换为模型可读的 JSON。
     *
     * 编号、文本、描述、范围、中心点、可交互属性与状态标记全部输出；密码控件遮蔽文本类字段，
     * 只保留结构信息与遮蔽标记，避免明文口令进入上下文。
     *
     * @return 节点 JSON
     * @author Joker.X
     */
    private fun AgentToolNode.toJson(): JsonObject = buildJsonObject {
        put("index", index)
        put("text", if (secret) "" else text.orEmpty())
        put("desc", if (secret) "" else desc.orEmpty())
        put(
            "bounds",
            buildJsonArray {
                add(bounds.left)
                add(bounds.top)
                add(bounds.right)
                add(bounds.bottom)
            },
        )
        put(
            "center",
            buildJsonObject {
                put("x", bounds.centerX.roundToInt())
                put("y", bounds.centerY.roundToInt())
            },
        )
        put("clickable", clickable)
        put("editable", editable)
        put("focused", focused)
        put("states", buildJsonArray { states.sorted().forEach { state -> add(state) } })
        put("secret", secret)
        if (!secret) {
            resourceId?.let { value -> put("view_id", value) }
            className?.let { value -> put("class", value) }
            hint?.takeIf { value -> value.isNotBlank() }?.let { value -> put("hint", value) }
            error?.takeIf { value -> value.isNotBlank() }?.let { value -> put("error", value) }
        }
    }

    /** 工具名、状态取值与面向模型的结果说明。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "observe_screen"

        /** 未请求 UI 树时的状态。 */
        const val UI_TREE_NOT_REQUESTED = "not_requested"

        /** 请求了 UI 树但没有节点时的状态。 */
        const val UI_TREE_EMPTY = "empty"

        /** 取得可用节点时的状态。 */
        const val UI_TREE_OK = "ok"

        /** 无障碍服务未连接。 */
        const val MESSAGE_ACCESSIBILITY_UNAVAILABLE =
            "无障碍服务未连接，无法观察屏幕；提示用户开启 DeftHand 无障碍服务后重试。"

        /** 窗口不可读。 */
        const val MESSAGE_PERMISSION_DENIED =
            "无障碍服务已连接，但读不到当前窗口（授权被系统收回、窗口受保护或当前没有可读窗口）；" +
                "确认授权状态，或改用其它工具获取信息。"

        /** 采集失败。 */
        const val MESSAGE_CAPTURE_FAILED = "屏幕采集失败，未取得界面内容；稍后重试或改用其它工具。"

        /** 没有可用元素。 */
        const val MESSAGE_NO_ELEMENTS =
            "当前界面未采集到可用节点，也没有可识别的文字；设置 include_screenshot=true 查看画面，" +
                "或改用坐标类工具定位。"

        /** 坐标系说明。 */
        const val NOTE_COORDINATE =
            "ui_nodes 的 bounds 与 center 使用 screen（真实屏幕像素），可直接作为 coordinate_space=screen 的坐标；" +
                "看截图定位用 normalized（0–999）。"

        /** 观察有效期说明。 */
        const val NOTE_OBSERVATION =
            "节点动作必须原样携带本次 observation_id；超过有效期或界面变化后重新调用 observe_screen。"

        /** 已附图说明。 */
        const val NOTE_SCREENSHOT_ATTACHED =
            "截图为带节点编号的缩放 JPEG，原始像素见 width/height；使用 screenshot 坐标空间时按此尺寸取值。"

        /** 请求了截图但未生成。 */
        const val NOTE_SCREENSHOT_MISSING = "截图未生成；改用节点或坐标定位。"

        /** 未请求截图。 */
        const val NOTE_SCREENSHOT_NOT_REQUESTED =
            "未请求截图；需要颜色、图像或空间布局时显式设置 include_screenshot=true。"
    }
}
