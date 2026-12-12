package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.browser.screenshot

/**
 * 屏幕观察工具执行器测试。
 *
 * 覆盖参数默认值与上下界裁剪、截图开关组合、节点列表字段、观察快照登记与失效、
 * 三类采集失败的原因码以及密码控件遮蔽。
 *
 * @author Joker.X
 */
class ObserveScreenToolHandlerTest {

    /** 屏幕观察数据来源假实现。 */
    private val source = FakeAgentScreenObservationSource()

    /** 观察快照仓库。 */
    private val store = AgentToolObservationStore()

    /** 待测执行器。 */
    private val handler = ObserveScreenToolHandler(source, store)

    /** 默认快照节点。 */
    private val nodes = listOf(
        AgentToolNode(
            index = 1,
            text = "搜索",
            desc = "搜索按钮",
            bounds = AgentToolBounds(0, 100, 300, 220),
            clickable = true,
            resourceId = "search",
            className = "Button",
            states = setOf("selected"),
        ),
        AgentToolNode(
            index = 2,
            desc = "输入框",
            bounds = AgentToolBounds(0, 240, 1080, 360),
            editable = true,
            hint = "输入关键词",
            focused = true,
        ),
    )

    /** 构造采集结果。 */
    private fun captured(
        nodes: List<AgentToolNode> = this.nodes,
        ocrText: String? = null,
        image: ModelImage? = null,
        screenshotSize: AgentToolSize? = null,
        truncated: Boolean = false,
        fingerprintNodes: List<AgentToolNode> = nodes,
    ): AgentScreenCapture.Captured = AgentScreenCapture.Captured(
        packageName = "com.example.app",
        nodes = nodes,
        ocrText = ocrText,
        image = image,
        screenshotSize = screenshotSize,
        screenSize = AgentToolSize(1080, 2400),
        truncated = truncated,
        fingerprintNodes = fingerprintNodes,
    )

    /** 执行一次观察。 */
    private fun execute(arguments: String = "{}"): AgentToolOutcome = runBlocking {
        handler.execute(assertNotNull(AgentToolArguments.parse(arguments)))
    }

    /** 默认参数只返回节点，并登记观察快照。 */
    @Test
    fun `默认参数只返回节点`() {
        source.capture = captured()
        val outcome = execute()
        assertNull(outcome.codeOrNull())
        assertTrue(outcome.booleanOrFalse("ok"))

        val request = source.requests.single()
        assertFalse(request.includeScreenshot)
        assertTrue(request.includeUiTree)
        assertEquals(60, request.maxNodes)

        val payload = outcome.payload
        assertEquals("com.example.app", payload.getValue("package_name").jsonPrimitive.content)
        assertEquals("60", payload.getValue("node_limit").jsonPrimitive.content)
        assertEquals("2", payload.getValue("node_count").jsonPrimitive.content)
        assertEquals("ok", payload.getValue("ui_tree_status").jsonPrimitive.content)
        assertEquals("false", payload.getValue("ui_tree_truncated").jsonPrimitive.content)
        assertEquals("screen", payload.getValue("coordinate_space").jsonPrimitive.content)
        assertEquals("30000", payload.getValue("observation_ttl_ms").jsonPrimitive.content)
        assertFalse(payload.getValue("screenshot").jsonObject.getValue("attached").jsonPrimitive.boolean)

        val observation = assertNotNull(store.latest())
        assertEquals(payload.getValue("observation_id").jsonPrimitive.content, observation.id)
        assertEquals(nodes, observation.nodes)
        assertEquals(AgentToolSize(1080, 2400), payload.getValue("screen").jsonObject.let { screen ->
            AgentToolSize(
                screen.getValue("width").jsonPrimitive.int,
                screen.getValue("height").jsonPrimitive.int,
            )
        })
    }

    /** 节点列表携带编号、文本、范围、中心点与状态标记。 */
    @Test
    fun `节点列表字段完整`() {
        source.capture = captured()
        val first = execute().payload.getValue("ui_nodes").jsonArray[0].jsonObject
        assertEquals("1", first.getValue("index").jsonPrimitive.content)
        assertEquals("搜索", first.getValue("text").jsonPrimitive.content)
        assertEquals("搜索按钮", first.getValue("desc").jsonPrimitive.content)
        assertEquals(
            listOf(0, 100, 300, 220),
            first.getValue("bounds").jsonArray.map { element -> element.jsonPrimitive.int },
        )
        assertEquals("150", first.getValue("center").jsonObject.getValue("x").jsonPrimitive.content)
        assertEquals("160", first.getValue("center").jsonObject.getValue("y").jsonPrimitive.content)
        assertTrue(first.getValue("clickable").jsonPrimitive.boolean)
        assertFalse(first.getValue("editable").jsonPrimitive.boolean)
        assertEquals(
            listOf("selected"),
            first.getValue("states").jsonArray.map { element -> element.jsonPrimitive.content },
        )
        assertEquals("search", first.getValue("view_id").jsonPrimitive.content)

        val second = execute().payload.getValue("ui_nodes").jsonArray[1].jsonObject
        assertTrue(second.getValue("editable").jsonPrimitive.boolean)
        assertTrue(second.getValue("focused").jsonPrimitive.boolean)
        assertEquals("输入关键词", second.getValue("hint").jsonPrimitive.content)
    }

    /** 展示节点与界面指纹节点分离，OCR 融合节点不参与指纹。 */
    @Test
    fun `观察快照区分展示节点与指纹节点`() {
        val ocrNode = AgentToolNode(
            index = 3,
            text = "OCR 文字",
            bounds = AgentToolBounds(0, 400, 300, 460),
            clickable = true,
        )
        source.capture = captured(nodes = nodes + ocrNode, fingerprintNodes = nodes)
        execute()
        val observation = assertNotNull(store.latest())
        assertEquals(3, observation.nodes.size)
        assertEquals(nodes, observation.fingerprintNodes)
    }

    /** 节点数上下界被裁剪到合法范围。 */
    @Test
    fun `节点数裁剪到上下界`() {
        source.capture = captured()
        val lower = execute("""{"max_nodes":0}""")
        assertEquals(1, source.requests.last().maxNodes)
        assertEquals("1", lower.payload.getValue("node_limit").jsonPrimitive.content)

        val upper = execute("""{"max_nodes":999}""")
        assertEquals(120, source.requests.last().maxNodes)
        assertEquals("120", upper.payload.getValue("node_limit").jsonPrimitive.content)
    }

    /** 截图开关与附件、截图尺寸同时生效。 */
    @Test
    fun `截图开启时附加图片与尺寸`() {
        val image = ModelImage(
            reference = "data:image/jpeg;base64,AAAA",
            mimeType = "image/jpeg",
            bytes = 3,
            width = 540,
            height = 1200,
            source = "observe_screen",
        )
        source.capture = captured(image = image, screenshotSize = AgentToolSize(540, 1200))
        val outcome = execute("""{"include_screenshot":true}""")
        assertTrue(source.requests.single().includeScreenshot)
        assertEquals(listOf(image), outcome.images)

        val screenshot = outcome.payload.getValue("screenshot").jsonObject
        assertTrue(screenshot.getValue("attached").jsonPrimitive.boolean)
        assertEquals("540", screenshot.getValue("width").jsonPrimitive.content)
        assertEquals("1200", screenshot.getValue("height").jsonPrimitive.content)
        assertEquals(AgentToolSize(540, 1200), assertNotNull(store.latest()).screenshotSize)
    }

    /** 关闭 UI 树时仍提供 OCR 文字，并清空旧快照。 */
    @Test
    fun `关闭 UI 树时提供 OCR 文字`() {
        source.capture = captured()
        val previous = execute()
        val previousId = previous.payload.getValue("observation_id").jsonPrimitive.content
        assertNotNull(store.find(previousId))

        source.capture = captured(ocrText = "登录\n注册")
        val outcome = execute("""{"include_ui_tree":false}""")
        val payload = outcome.payload
        assertFalse(payload.containsKey("ui_nodes"))
        assertEquals("not_requested", payload.getValue("ui_tree_status").jsonPrimitive.content)
        assertEquals("登录\n注册", payload.getValue("ocr_text").jsonPrimitive.content)
        assertFalse(payload.containsKey("observation_id"))
        assertNull(store.find(previousId))
        assertNull(store.latest())
    }

    /** 没有节点但附图时仍返回成功，并标记空树。 */
    @Test
    fun `空节点附图时返回空树标记`() {
        val image = ModelImage(
            reference = "data:image/jpeg;base64,AAAA",
            mimeType = "image/jpeg",
            bytes = 3,
            width = 540,
            height = 1200,
        )
        source.capture = captured(nodes = emptyList(), image = image, screenshotSize = AgentToolSize(540, 1200))
        val outcome = execute()
        assertNull(outcome.codeOrNull())
        assertEquals("empty", outcome.payload.getValue("ui_tree_status").jsonPrimitive.content)
        assertFalse(outcome.payload.containsKey("observation_id"))
        assertEquals(listOf(image), outcome.images)
        assertNull(store.latest())
    }

    /** 三类失败返回互不相同的原因码。 */
    @Test
    fun `三类失败原因码互不相同`() {
        source.connected = false
        val unavailable = execute().codeOrNull()

        source.connected = true
        source.capture = AgentScreenCapture.WindowUnreadable
        val denied = execute().codeOrNull()

        source.capture = captured(nodes = emptyList())
        val empty = execute().codeOrNull()

        assertEquals(AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE, unavailable)
        assertEquals(AgentToolErrorCodes.ACCESSIBILITY_PERMISSION_DENIED, denied)
        assertEquals(AgentToolErrorCodes.NO_SCREEN_ELEMENTS, empty)
        assertEquals(3, setOf(unavailable, denied, empty).size)
    }

    /** 采集异常返回独立原因码。 */
    @Test
    fun `采集失败返回专用原因码`() {
        source.capture = AgentScreenCapture.CaptureFailed
        assertEquals(AgentToolErrorCodes.SCREEN_CAPTURE_FAILED, execute().codeOrNull())
    }

    /** 密码控件遮蔽文本类字段。 */
    @Test
    fun `密码控件遮蔽内容`() {
        source.capture = captured(
            nodes = listOf(
                AgentToolNode(
                    index = 1,
                    text = "hunter2",
                    desc = "密码",
                    bounds = AgentToolBounds(0, 0, 400, 120),
                    editable = true,
                    secret = true,
                    hint = "请输入密码",
                ),
            ),
        )
        val node = execute().payload.getValue("ui_nodes").jsonArray[0].jsonObject
        assertEquals("", node.getValue("text").jsonPrimitive.content)
        assertEquals("", node.getValue("desc").jsonPrimitive.content)
        assertEquals("true", node.getValue("secret").jsonPrimitive.content)
        assertFalse(node.containsKey("hint"))
    }

    /** observation_id 按快照有效期过期。 */
    @Test
    fun `观察快照按有效期过期`() {
        source.capture = captured()
        execute()
        val observation = assertNotNull(store.latest())
        assertFalse(AgentObservationFreshness.isExpired(observation, observation.capturedAtMillis))
        assertTrue(
            AgentObservationFreshness.isExpired(
                observation,
                observation.capturedAtMillis + AgentObservationFreshness.MAX_AGE_MILLIS + 1L,
            ),
        )
        assertNull(store.find("other-observation"))
    }
}
