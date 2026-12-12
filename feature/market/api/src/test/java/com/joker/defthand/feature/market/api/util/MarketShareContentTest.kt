package com.joker.defthand.feature.market.api.util

import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5

/**
 * 市场方案正文构造测试。
 *
 * 方案正文直接决定市场侧的审核与回放，因此需要锁住两件事：
 * 录制正文只提交名称与步骤，且步骤字段可按服务端口径独立解析；规则正文保持订阅结构可往返。
 *
 * @author Joker.X
 */
class MarketShareContentTest {

    @Test
    fun recordContentKeepsNameAndStepsOnly() {
        val macro = RecordMacro(
            id = "macro-1",
            name = "每日签到",
            categoryId = "default",
            steps = listOf(
                RecordStep(type = RecordStepType.CLICK, startX = 0.5f, startY = 0.25f),
                RecordStep(
                    type = RecordStepType.SWIPE,
                    startX = 0.2f,
                    startY = 0.8f,
                    endX = 0.2f,
                    endY = 0.3f,
                    durationMs = 320L,
                    delayMs = 600L,
                ),
            ),
        )

        val decoded = Json.parseToJsonElement(MarketShareContent.recordContent(macro)).jsonObject

        assertEquals("每日签到", decoded.getValue("name").jsonPrimitive.content)
        // 本地宏标识与分类只属于设备，不随方案上传。
        assertTrue("id" !in decoded.keys, "录制正文不应包含本地宏标识")
        assertTrue("categoryId" !in decoded.keys, "录制正文不应包含本地分类")

        val steps = decoded.getValue("steps").jsonArray
        assertEquals(2, steps.size)
        assertEquals("CLICK", steps[0].stepType())
        assertEquals("SWIPE", steps[1].stepType())
        assertEquals(0.5f, steps[0].stepCoord("startX"))
        assertEquals(320L, steps[1].jsonObject.getValue("durationMs").jsonPrimitive.content.toLong())
    }

    @Test
    fun recordDurationAggregatesGestureAndDelay() {
        val macro = RecordMacro(
            id = "macro-2",
            name = "长按清理",
            categoryId = "default",
            steps = listOf(
                RecordStep(type = RecordStepType.LONG_PRESS, startX = 0.3f, startY = 0.4f, durationMs = 700L),
                RecordStep(type = RecordStepType.BACK, startX = 0f, startY = 0f, delayMs = 400L),
            ),
        )

        assertEquals(1_100L, MarketShareContent.recordDurationMillis(macro))
    }

    @Test
    fun ruleContentRoundTripsThroughSubscription() {
        val original = com.joker.defthand.feature.rule.api.model.RawSubscription.parse(
            """
            {
              id: -1,
              name: '本地订阅',
              version: 3,
              globalGroups: [{ key: 1, name: '开屏广告', rules: [] }],
              apps: [],
            }
            """.trimIndent(),
        )

        val encoded = MarketShareContent.ruleContent(original)
        val decoded = com.joker.defthand.feature.rule.api.model.SubscriptionJson5.decode(encoded)

        assertEquals(original.name, decoded.name)
        assertEquals(original.version, decoded.version)
        assertEquals(original.globalGroups.map { it.key }, decoded.globalGroups.map { it.key })
        assertEquals(original.rulesSize, decoded.rulesSize)
    }

    /**
     * 读取步骤类型字段。
     *
     * @return 步骤类型文本
     * @author Joker.X
     */
    private fun kotlinx.serialization.json.JsonElement.stepType(): String =
        jsonObject.getValue("type").jsonPrimitive.content

    /**
     * 读取步骤坐标字段。
     *
     * @param name 字段名
     * @return 坐标值
     * @author Joker.X
     */
    private fun kotlinx.serialization.json.JsonElement.stepCoord(name: String): Float =
        jsonObject.getValue(name).jsonPrimitive.content.toFloat()
}
