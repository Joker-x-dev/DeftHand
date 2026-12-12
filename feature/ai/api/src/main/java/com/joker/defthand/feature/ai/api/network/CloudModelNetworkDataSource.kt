package com.joker.defthand.feature.ai.api.network

/**
 * 云端模型接口数据源。
 *
 * 屏蔽 OpenAI 兼容协议的地址归一化与响应差异，对上层只暴露「模型 ID 列表」。
 *
 * @author Joker.X
 */
interface CloudModelNetworkDataSource {

    /**
     * 拉取用户自建接口的可用模型 ID 列表。
     *
     * @param baseUrl 用户填写的接口地址，可带或不带 `/v1` 与 `/models`
     * @param apiKey 用户填写的 API Key，为空时不附带鉴权头
     * @return 模型 ID 列表
     * @author Joker.X
     */
    suspend fun fetchModelIds(baseUrl: String, apiKey: String): List<String>
}
