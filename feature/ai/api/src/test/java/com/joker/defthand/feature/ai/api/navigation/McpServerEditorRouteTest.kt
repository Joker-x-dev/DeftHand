package com.joker.defthand.feature.ai.api.navigation

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * MCP 编辑导航的模式恢复与参数边界。
 */
class McpServerEditorRouteTest {

    /** 新增路由恢复后仍使用空白草稿。 */
    @Test
    fun restoreNewServer() {
        val encoded = Json.encodeToString(AiRoutes.McpServerEditor())
        assertNull(Json.decodeFromString<AiRoutes.McpServerEditor>(encoded).serverId)
    }

    /** 编辑路由只保存服务器标识，恢复时按原标识加载。 */
    @Test
    fun restoreExistingServer() {
        val route = AiRoutes.McpServerEditor("weather-1")
        val encoded = Json.encodeToString(route)
        assertEquals(setOf("serverId"), Json.parseToJsonElement(encoded).jsonObject.keys)
        assertEquals(route, Json.decodeFromString<AiRoutes.McpServerEditor>(encoded))
    }
}
