package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.ProviderEditorField
import kotlin.test.assertEquals
import org.junit.Test

/** 供应商分组标题与首行共用一个列表位置。 */
class ProviderEditorRowTest {
    /** API Key 模式由协议行承载标题，请求头和模型各自只占一项。 */
    @Test
    fun apiKeyRows() {
        val draft = ProviderConfigDraft()
        assertEquals(1, providerEditorErrorIndex(draft, ProviderEditorField.Name))
        assertEquals(2, providerEditorErrorIndex(draft, ProviderEditorField.BaseUrl))
        assertEquals(3, providerEditorErrorIndex(draft, ProviderEditorField.ApiKey))
        val headers = providerEditorErrorIndex(draft, ProviderEditorField.Header(42, false))
        assertEquals(headers + 1, providerEditorErrorIndex(draft, ProviderEditorField.CustomBody))
        assertEquals(headers + 2, providerEditorErrorIndex(draft, ProviderEditorField.Model))
    }

    /** 订阅模式隐藏协议行，名称位于首项，授权区和测试行都在请求头之前。 */
    @Test
    fun subscriptionRows() {
        val draft = ProviderConfigDraft(authMode = ProviderAuthModes.OPENAI_CHATGPT)
        assertEquals(0, providerEditorErrorIndex(draft, ProviderEditorField.Name))
        val headers = if (draft.accountLoginSupported) 4 else 3
        assertEquals(headers, providerEditorErrorIndex(draft, ProviderEditorField.Header(7, true)))
        assertEquals(headers + 3, providerEditorErrorIndex(draft, ProviderEditorField.ContextWindow))
    }
}
