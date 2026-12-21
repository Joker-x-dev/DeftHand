package com.joker.defthand.feature.ai.api.datastore

/**
 * AI 生图凭据本地数据源。
 *
 * 与普通设置分开存储；读取时若密文损坏或密钥不可用必须抛出
 * `ImageGenCredentialsUnavailable`，由页面阻止写入并提示重试。
 *
 * @author Joker.X
 */
interface ImageGenCredentialsStoreDataSource {

    /**
     * 读取已保存的生图凭据。
     *
     * @return 已保存凭据，未保存时为空凭据
     * @throws IllegalStateException 密文无法解密时
     * @author Joker.X
     */
    suspend fun readCredentials(): ImageGenCredentials

    /**
     * 保存生图凭据。
     *
     * @param credentials 生图凭据
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeCredentials(credentials: ImageGenCredentials): Result<Unit>
}
