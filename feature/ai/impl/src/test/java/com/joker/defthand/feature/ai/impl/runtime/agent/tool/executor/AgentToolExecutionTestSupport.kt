package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 工具执行层测试支撑。
 *
 * 提供动作执行接口与需求注册表的假实现，并收敛结果断言所需的 JSON 取值，
 * 使执行器判定可以在无设备、无 Android 运行时的 JVM 环境中验证。
 *
 * @author Joker.X
 */
internal class FakeAgentToolActionGateway : AgentToolActionGateway {

    /** 无障碍通道连接状态。 */
    var connected: Boolean = true

    /** 屏幕尺寸。 */
    var screen: AgentToolSize? = AgentToolSize(1080, 2400)

    /** 当前界面节点。 */
    var nodes: List<AgentToolNode>? = emptyList()

    /** 界面签名序列，多于一个元素时按调用顺序逐个返回。 */
    var signatures: MutableList<String?> = mutableListOf("a", "b")

    /** 点击记录。 */
    val taps: MutableList<AgentToolPoint> = mutableListOf()

    /** 点击派发结果。 */
    var tapResult: Boolean = true

    /** 点击派发前的挂起回调，供并发与取消测试控制执行时机。 */
    var onTap: suspend (AgentToolPoint) -> Unit = {}

    /** 长按记录。 */
    val longPresses: MutableList<Pair<AgentToolPoint, Long>> = mutableListOf()

    /** 长按派发结果。 */
    var longPressResult: Boolean = true

    /** 滑动记录。 */
    val swipes: MutableList<Triple<AgentToolPoint, AgentToolPoint, Long>> = mutableListOf()

    /** 滑动派发结果。 */
    var swipeResult: Boolean = true

    /** 文本写入记录。 */
    val inputs: MutableList<Pair<String, AgentTextMode>> = mutableListOf()

    /** 文本写入目标。 */
    var lastInputTarget: AgentToolNode? = null

    /** 文本写入结果。 */
    var inputTextResult: AgentTextInputResult = AgentTextInputResult.Applied(verified = true)

    /** 回车触发次数。 */
    var enterCount: Int = 0

    /** 回车触发结果。 */
    var pressEnterResult: Boolean = true

    /** 粘贴结果。 */
    var pasteResult: AgentClipboardPaste = AgentClipboardPaste.Pasted(3)

    /** 粘贴调用次数。 */
    var pasteCount: Int = 0

    /** 剪贴板读取结果。 */
    var clipboardRead: AgentClipboardRead = AgentClipboardRead.Empty

    /** 写入剪贴板的文本。 */
    val writtenClips: MutableList<String> = mutableListOf()

    /** 剪贴板写入结果。 */
    var writeClipboardResult: Boolean = true

    /** 全局动作记录。 */
    val globalActions: MutableList<AgentGlobalAction> = mutableListOf()

    /** 全局动作执行结果。 */
    var globalActionResult: Boolean = true

    /** 包可见性。 */
    var packageVisibility: AgentPackageVisibility = AgentPackageVisibility.VISIBLE

    /** 暂停记录。 */
    val pauses: MutableList<Long> = mutableListOf()

    /** 暂停回调，供测试推进假时钟。 */
    var onPause: (Long) -> Unit = {}

    override fun accessibilityConnected(): Boolean = connected

    override suspend fun screenSize(): AgentToolSize? = screen

    override suspend fun currentNodes(): List<AgentToolNode>? = nodes

    override suspend fun currentSignature(): String? =
        if (signatures.size > 1) signatures.removeAt(0) else signatures.firstOrNull()

    override suspend fun tap(point: AgentToolPoint): Boolean {
        onTap(point)
        taps += point
        return tapResult
    }

    override suspend fun longPress(point: AgentToolPoint, durationMs: Long): Boolean {
        longPresses += point to durationMs
        return longPressResult
    }

    override suspend fun swipe(
        from: AgentToolPoint,
        to: AgentToolPoint,
        durationMs: Long,
    ): Boolean {
        swipes += Triple(from, to, durationMs)
        return swipeResult
    }

    override suspend fun inputText(
        text: String,
        mode: AgentTextMode,
        target: AgentToolNode?,
    ): AgentTextInputResult {
        inputs += text to mode
        lastInputTarget = target
        return inputTextResult
    }

    override suspend fun pressEnter(): Boolean {
        enterCount += 1
        return pressEnterResult
    }

    override suspend fun pasteClipboard(): AgentClipboardPaste {
        pasteCount += 1
        return pasteResult
    }

    override suspend fun performGlobalAction(action: AgentGlobalAction): Boolean {
        globalActions += action
        return globalActionResult
    }

    override suspend fun readClipboard(): AgentClipboardRead = clipboardRead

    override suspend fun writeClipboard(text: String): Boolean {
        writtenClips += text
        return writeClipboardResult
    }

    override suspend fun packageVisible(packageName: String): AgentPackageVisibility =
        packageVisibility

    override suspend fun pause(durationMs: Long) {
        pauses += durationMs
        onPause(durationMs)
    }
}

/**
 * 屏幕观察数据来源假实现。
 *
 * 记录执行器发出的观察请求并回放预设采集结果，使参数裁剪、结果格式与错误码判定可以在
 * 无设备、无感知层的 JVM 环境中验证。
 *
 * @author Joker.X
 */
internal class FakeAgentScreenObservationSource : AgentScreenObservationSource {

    /** 无障碍通道连接状态。 */
    var connected: Boolean = true

    /** 采集结果。 */
    var capture: AgentScreenCapture = AgentScreenCapture.Captured(
        packageName = "com.example.app",
        nodes = emptyList(),
    )

    /** 收到的观察请求。 */
    val requests: MutableList<AgentScreenObservationRequest> = mutableListOf()

    override fun accessibilityConnected(): Boolean = connected

    override suspend fun capture(request: AgentScreenObservationRequest): AgentScreenCapture {
        requests += request
        return capture
    }
}

/**
 * 只读工具需求注册表假实现。
 *
 * @param requirements 工具名到执行条件的映射
 * @author Joker.X
 */
internal class FakeAgentToolRequirementRegistry(
    private val requirements: Map<String, LocalToolRequirement> = emptyMap(),
) : AgentToolRequirementRegistry {

    override val toolNames: Set<String>
        get() = requirements.keys

    override fun find(name: String): LocalToolRequirement? = requirements[name]

    override fun rootRequirement(name: String): RootRequirement =
        requirements.getValue(name).rootRequirement

    override fun requiresAccessibility(name: String): Boolean =
        requirements[name]?.accessibility == true

    override fun requiresGuiControl(name: String?): Boolean =
        requirements[name ?: return false]?.gui == true

    override fun requiresFreshObservation(name: String): Boolean =
        requirements[name]?.freshObservation == true
}

/**
 * 读取失败结果的原因码。
 *
 * @return 原因码，成功结果时为 null
 * @author Joker.X
 */
internal fun AgentToolOutcome.codeOrNull(): String? =
    (payload["code"] as? JsonPrimitive)?.contentOrNull

/**
 * 读取成功载荷中的布尔字段。
 *
 * @param key 字段名
 * @return 字段取值，缺失或类型不符时为 false
 * @author Joker.X
 */
internal fun AgentToolOutcome.booleanOrFalse(key: String): Boolean =
    (payload[key] as? JsonPrimitive)?.contentOrNull?.toBoolean() ?: false

/**
 * 读取成功载荷中的整数字段。
 *
 * @param key 字段名
 * @return 字段取值，缺失或类型不符时为 null
 * @author Joker.X
 */
internal fun AgentToolOutcome.intOrNull(key: String): Int? =
    (payload[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

/**
 * 解析工具结果文本中的 JSON 载荷。
 *
 * @return 结果载荷
 * @author Joker.X
 */
internal fun String.toPayload(): JsonObject = Json.parseToJsonElement(this).jsonObject

/**
 * 解析工具结果契约中的 JSON 载荷。
 *
 * @return 结果载荷
 * @author Joker.X
 */
internal fun ToolResult.payload(): JsonObject = content.toPayload()
/**
 * 图片附件通道假实现。
 *
 * 记录请求的引用并回放预设结果，使图片读取的路径校验与失败映射可以在无 Android 运行时的环境中验证。
 *
 * @author Joker.X
 */
internal class FakeAgentImageAttachmentSource : AgentImageAttachmentSource {

    /** 回放的读取结果。 */
    var result: AgentImageAttachment = AgentImageAttachment.Attached(
        ModelImage(
            reference = "data:image/jpeg;base64,AAAA",
            mimeType = "image/jpeg",
            bytes = 3,
            width = 1,
            height = 1,
        ),
    )

    /** 收到的图片引用。 */
    val references: MutableList<String> = mutableListOf()

    override suspend fun read(reference: String): AgentImageAttachment {
        references += reference
        return result
    }
}

/**
 * 记忆存储假实现。
 *
 * 以内存映射模拟键值存储，可注入读取失败，用于验证作用域隔离、版本语义与容量上限。
 *
 * @author Joker.X
 */
internal class FakeAgentMemoryStore : AgentMemoryStore {

    /** 存储内容。 */
    val entries: MutableMap<String, String> = mutableMapOf()

    /** 是否模拟读取失败。 */
    var failReads: Boolean = false

    /** 是否模拟写入失败。 */
    var failWrites: Boolean = false

    override fun read(key: String): String? {
        if (failReads) throw IllegalStateException("读取失败")
        return entries[key]
    }

    override fun write(key: String, content: String) {
        if (failWrites) throw IllegalStateException("写入失败")
        entries[key] = content
    }

    override fun remove(key: String) {
        entries.remove(key)
    }

    override fun keys(): List<String> = entries.keys.toList()
}

/**
 * 创建测试用文件沙箱。
 *
 * 使用 JVM 临时目录作为唯一根目录，测试结束时由调用方递归删除。
 *
 * @param root 根目录
 * @return 文件沙箱
 * @author Joker.X
 */
internal fun agentFileSandboxOf(root: File): AgentFileSandbox = AgentFileSandbox(listOf(root))
