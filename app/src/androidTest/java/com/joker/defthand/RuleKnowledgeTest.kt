package com.joker.defthand

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.joker.defthand.feature.ai.api.rule.RuleSelectorAuthoring
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.api.runtime.AiInferenceEngine
import com.joker.defthand.feature.ai.api.runtime.AiMessage
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test

/** 仅在显式指定 localRule 且设备已配置本地模型时执行真实推理。 */
class RuleKnowledgeTest {
    /** 验证大快照尾部目标、单一章节及端侧模型真实输出。 */
    @Test
    fun localSelector() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("localRule") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val entry = EntryPointAccessors.fromApplication(context, AutomationTestEntryPoint::class.java)
        val provider = entry.provider()
        val local = entry.localEngine()
        val target = NodeSnapshot(name = "Button", attributes = mapOf("vid" to "daily_bonus", "text" to "每日签到"))
        val others = List(100) { NodeSnapshot(name = "TextView", attributes = mapOf("text" to "条目$it")) }
        val root = NodeSnapshot(name = "FrameLayout", children = others + target)
        var expectedChapter = "优先使用唯一"
        val engine = object : AiInferenceEngine {
            /**
             * @param messages 编辑器实际提示
             * @param imageBase64 截图
             * @param onDelta 生成回调
             * @return 本地模型原始结果
             */
            override suspend fun chat(
                messages: List<AiMessage>,
                imageBase64: String?,
                onDelta: ((String, String) -> Unit)?,
            ): AiResponse {
                val prompt = messages.last().content
                check("每日签到" in prompt && "目标节点编号：101" in prompt)
                check(expectedChapter in prompt || "先用快照检查" in prompt)
                check(listOf("优先使用唯一", "列表可能复用", "先用快照检查", "以新快照为准").count { it in prompt } == 1)
                val chars = messages.sumOf { it.content.length }
                check(chars < 2200)
                val result = local.chat(messages)
                Log.i("RuleGuideTest", "输入字符=$chars，推理结果=${result::class.simpleName}")
                return result
            }
        }
        val isolated = object : AiEngineProvider by provider {
            /** @return 仅使用本地引擎 */
            override fun current(): AiInferenceEngine = engine

            /** @return 测试固定使用端侧通道 */
            override fun isLocalActive(): Boolean = true
        }
        runBlocking {
            withTimeout(10000) {
                while (provider.activeLocalModel() == null) delay(100)
            }
            val result = RuleSelectorAuthoring.suggest(isolated, root, target, "每日签到")
            check(result.suggestions.any { it.matchCount == 1 }) { result.rejected.toString() }

            // 列表中所有行复用相同的资源标识，仅文字能区分目标。
            expectedChapter = "列表可能复用"
            val row = NodeSnapshot(name = "Button", attributes = mapOf("vid" to "title", "text" to "每日签到"))
            val list = List(100) { NodeSnapshot(name = "Button", attributes = mapOf("vid" to "title", "text" to "选项$it")) }
            val page = NodeSnapshot(name = "List", children = list + row)
            val repeated = RuleSelectorAuthoring.suggest(isolated, page, row, "每日签到")
            check(repeated.suggestions.isNotEmpty() && repeated.suggestions.all { it.matchCount == 1 }) {
                repeated.rejected.toString()
            }
        }
    }
}
