package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.impl.R
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 网页设置页控件契约测试。
 *
 * 确认设置模型只剩下默认搜索与读取所需的参数，搜索接口地址、凭据、未配置提示与调用约定
 * 不再出现在持久化契约与页面文案资源中。
 *
 * @author Joker.X
 */
class WebToolsSettingsControlsTest {

    @Test
    fun settingsModelKeepsOnlyDefaultBackendParameters() {
        val names = AiWebToolSettings.serializer().descriptor.elementNames.toList()

        assertEquals(
            listOf("searchBackend", "fetchTimeoutSeconds", "fetchMaxChars", "openBrowserPageOnUse"),
            names,
        )
    }

    @Test
    fun removedSearchEndpointControlsHaveNoResources() {
        val ids = R.string::class.java.declaredFields.map { field -> field.name }.toSet()
        val removed = listOf(
            "ai_web_tools_search_base_url",
            "ai_web_tools_search_key",
            "ai_web_tools_search_contract",
            "ai_web_tools_search_not_configured",
            "ai_web_tools_search_configured",
            "ai_web_tools_search_service",
            "ai_web_tools_fetch_service",
        )

        removed.forEach { name ->
            assertFalse("网页设置页不应再定义 " + name, name in ids)
        }
    }
}
