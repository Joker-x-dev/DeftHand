package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.BuiltinProvider
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders

/**
 * 构造供应商选择目录。
 *
 * 首项固定为自定义配置，其后按目录展示顺序排列内置服务商；列表页的选择弹层与表单页的新增预填
 * 共用同一份目录，避免两处各自维护顺序与预填字段。
 *
 * @param customName 自定义配置的展示名称
 * @return 可选供应商目录
 * @author Joker.X
 */
internal fun providerProfiles(customName: String): List<ProviderProfile> = buildList {
    add(ProviderProfile.custom(customName))
    BuiltinProviders.PROVIDERS.sortedBy(BuiltinProvider::sortOrder).forEach { provider ->
        add(
            ProviderProfile(
                id = provider.id,
                name = provider.name,
                providerType = provider.providerType,
                providerSourceType = provider.providerSourceType,
                baseUrl = provider.baseUrl,
                authMode = provider.authMode,
                openAiEndpointMode = provider.openAiEndpointMode,
                systemPrompt = provider.defaultSystemPrompt,
                protocol = provider.toProviderConfig().effectiveProtocol,
            ),
        )
    }
}
