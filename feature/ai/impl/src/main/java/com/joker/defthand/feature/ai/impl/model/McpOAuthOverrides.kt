package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential

/**
 * OAuth 客户端高级覆盖项合并。
 *
 * 编辑表单的 Client Secret 输入框不回显已保存密钥，留空表示沿用原值；Client ID 与 Scope
 * 以输入为准，清空即移除覆盖并使用默认发现结果。
 *
 * @param clientId 预注册 Client ID 输入
 * @param clientSecret 预注册 Client Secret 输入，空值保留原有密钥
 * @param scope Scope 覆盖输入
 * @return 合并高级覆盖项后的凭据，令牌与其他元数据保持不变
 * @author Joker.X
 */
internal fun McpOAuthCredential.withEditedOAuthOverrides(
    clientId: String,
    clientSecret: String,
    scope: String,
): McpOAuthCredential = copy(
    customClientId = clientId.trim(),
    customClientSecret = clientSecret.trim().ifBlank { customClientSecret },
    customScope = scope.trim(),
)
