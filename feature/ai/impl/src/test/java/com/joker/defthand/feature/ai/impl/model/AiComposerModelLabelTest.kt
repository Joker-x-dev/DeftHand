package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import kotlin.test.assertEquals
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.providerName

/**
 * 输入栏模型标签映射测试。
 *
 * 标签必须准确反映当前生效的模型来源：端侧模型优先、云端展示选中配置的名称、都缺失时提示未配置；
 * 该映射是「配置完成后输入栏仍显示未配置」的直接回归点。
 *
 * @author Joker.X
 */
class AiComposerModelLabelTest {

    /** 未配置文案。 */
    private val unconfigured = "未配置"

    /** 只选中端侧模型时展示端侧模型名。 */
    @Test
    fun `端侧模型优先展示名称`() {
        assertEquals(
            "Gemma 4 E2B",
            composerModelLabel(
                useLocalModel = true,
                localModelName = "Gemma 4 E2B",
                providerConfig = config(providerName = "DeepSeek", model = "deepseek-chat"),
                unconfiguredText = unconfigured,
            ),
        )
    }

    /** 业界常见状态：端侧模式没有可用端侧模型时，回落到已选中的供应商配置。 */
    @Test
    fun `端侧模式缺少模型名时回落到供应商配置`() {
        assertEquals(
            "DeepSeek",
            composerModelLabel(
                useLocalModel = true,
                localModelName = " ",
                providerConfig = config(providerName = "DeepSeek", model = "deepseek-chat"),
                unconfiguredText = unconfigured,
            ),
        )
    }

    /** 端侧模式没有可用端侧模型且未配置供应商时展示未配置。 */
    @Test
    fun `端侧模式与供应商配置都缺失时回落未配置`() {
        assertEquals(
            unconfigured,
            composerModelLabel(
                useLocalModel = true,
                localModelName = null,
                providerConfig = null,
                unconfiguredText = unconfigured,
            ),
        )
    }

    /** 未选中供应商配置时仍展示已选端侧模型名，避免丢失既有端侧入口。 */
    @Test
    fun `未选中供应商配置时展示端侧模型名`() {
        assertEquals(
            "Gemma 4 E2B",
            composerModelLabel(
                useLocalModel = false,
                localModelName = "Gemma 4 E2B",
                providerConfig = null,
                unconfiguredText = unconfigured,
            ),
        )
    }

    /** 选中供应商配置时展示其名称，而不是未配置。 */
    @Test
    fun `云配置展示配置名称`() {
        assertEquals(
            "主用 DeepSeek",
            composerModelLabel(
                useLocalModel = false,
                localModelName = "Gemma 4 E2B",
                providerConfig = config(providerName = "主用 DeepSeek", model = "deepseek-chat"),
                unconfiguredText = unconfigured,
            ),
        )
    }

    /** 配置未命名时回落到模型标识。 */
    @Test
    fun `配置未命名时回落到模型名`() {
        assertEquals(
            "deepseek-chat",
            composerModelLabel(
                useLocalModel = false,
                localModelName = null,
                providerConfig = config(providerName = "", model = "deepseek-chat"),
                unconfiguredText = unconfigured,
            ),
        )
    }

    /** 名称为空且模型都缺失时回落未配置。 */
    @Test
    fun `配置与模型都为空时回落未配置`() {
        assertEquals(
            unconfigured,
            composerModelLabel(
                useLocalModel = false,
                localModelName = null,
                providerConfig = config(providerName = "", model = ""),
                unconfiguredText = unconfigured,
            ),
        )
    }

    /** 没有任何选中配置时展示未配置。 */
    @Test
    fun `无选中配置时展示未配置`() {
        assertEquals(
            unconfigured,
            composerModelLabel(
                useLocalModel = false,
                localModelName = null,
                providerConfig = null,
                unconfiguredText = unconfigured,
            ),
        )
    }

    /**
     * 构造测试用供应商配置。
     *
     * @param providerName 配置名称
     * @param model 模型标识
     * @return 供应商配置
     * @author Joker.X
     */
    private fun config(providerName: String, model: String): AiProviderConfig = AiProviderConfig(
        configId = "cfg-1",
        providerName = providerName,
        model = model,
        baseUrl = "https://api.deepseek.com",
        apiKey = "secret",
    )
}
