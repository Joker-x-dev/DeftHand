package com.joker.defthand.feature.ai.api.datastore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 基于 Android Keystore 的 MCP 凭据安全存储。
 *
 * 令牌与 OAuth 凭据只以 AES/GCM 密文保存在应用私有偏好中，密钥由 Android Keystore 生成并持有，
 * 不随应用数据备份导出。读写都在 IO 线程执行；密文损坏或密钥失效时读取回落为 null，
 * 使上层按未授权处理并引导重新授权，而不是抛出导致页面崩溃的异常。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
@Singleton
internal class McpServerSecretStoreImpl @Inject constructor(
    @param:ApplicationContext context: Context,
) : McpServerSecretStore {

    /** 凭据密文偏好。 */
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    /** OAuth 凭据 JSON 编解码器。 */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    /** 读取 Bearer 令牌。 */
    override suspend fun readBearerToken(serverId: String): String? = withContext(Dispatchers.IO) {
        synchronized(lock) { decrypt(tokenKey(serverId))?.takeIf { it.isNotBlank() } }
    }

    /** 保存或清除 Bearer 令牌。 */
    override suspend fun writeBearerToken(serverId: String, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        val normalized = token.trim()
        if (normalized.isBlank()) return@withContext removeBearerLocked(serverId)
        runCatching { synchronized(lock) { encrypt(tokenKey(serverId), normalized) } }
    }

    /** 清除 Bearer 令牌。 */
    override suspend fun removeBearerToken(serverId: String): Result<Unit> = withContext(Dispatchers.IO) {
        removeBearerLocked(serverId)
    }

    /** 读取 OAuth 凭据。 */
    override suspend fun readOAuthCredential(serverId: String): McpOAuthCredential? = withContext(Dispatchers.IO) {
        val plaintext = synchronized(lock) { decrypt(oauthKey(serverId)) } ?: return@withContext null
        runCatching { json.decodeFromString<McpOAuthCredential>(plaintext) }.getOrNull()
    }

    /** 保存 OAuth 凭据。 */
    override suspend fun writeOAuthCredential(serverId: String, credential: McpOAuthCredential): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val plaintext = json.encodeToString(credential)
                synchronized(lock) { encrypt(oauthKey(serverId), plaintext) }
            }
        }

    /** 清除 OAuth 凭据。 */
    override suspend fun removeOAuthCredential(serverId: String): Result<Unit> = withContext(Dispatchers.IO) {
        removeOAuthLocked(serverId)
    }

    /** 清除全部凭据。 */
    override suspend fun clear(serverId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val removed = preferences.edit()
            .remove(tokenKey(serverId))
            .remove(oauthKey(serverId))
            .commit()
        if (removed) Result.success(Unit) else Result.failure(IllegalStateException("MCP 凭据删除失败"))
    }

    /**
     * 清除 Bearer 令牌。
     *
     * @param serverId 服务器标识
     * @return 清除结果
     * @author Joker.X
     */
    private fun removeBearerLocked(serverId: String): Result<Unit> =
        if (preferences.edit().remove(tokenKey(serverId)).commit()) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("MCP 凭据删除失败"))
        }

    /**
     * 清除 OAuth 凭据。
     *
     * @param serverId 服务器标识
     * @return 清除结果
     * @author Joker.X
     */
    private fun removeOAuthLocked(serverId: String): Result<Unit> =
        if (preferences.edit().remove(oauthKey(serverId)).commit()) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("MCP 凭据删除失败"))
        }

    /**
     * 解密指定键的密文。
     *
     * @param key 偏好键
     * @return 明文，缺失或密文不可解密时为 null
     * @author Joker.X
     */
    private fun decrypt(key: String): String? {
        val encoded = preferences.getString(key, null) ?: return null
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            require(payload.size > GCM_IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(GCM_TAG_BITS, payload, 0, GCM_IV_BYTES),
            )
            cipher.doFinal(payload, GCM_IV_BYTES, payload.size - GCM_IV_BYTES).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    /**
     * 加密并写入指定键。
     *
     * @param key 偏好键
     * @param plaintext 明文
     * @throws IllegalStateException 持久化失败时
     * @author Joker.X
     */
    private fun encrypt(key: String, plaintext: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + encrypted
        check(
            preferences.edit().putString(key, Base64.encodeToString(payload, Base64.NO_WRAP)).commit(),
        ) { "MCP 凭据保存失败" }
    }

    /**
     * 读取或创建 Keystore AES 密钥。
     *
     * @return AES 密钥
     * @author Joker.X
     */
    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generateKey()
        }
    }

    /** Bearer 令牌偏好键。 */
    private fun tokenKey(serverId: String): String = "bearer_$serverId"

    /** OAuth 凭据偏好键。 */
    private fun oauthKey(serverId: String): String = "oauth_$serverId"

    private companion object {

        /** 凭据偏好文件名。 */
        const val PREFERENCES_NAME = "defthand_mcp_secrets"

        /** Android Keystore 提供者。 */
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"

        /** AES 密钥别名。 */
        const val KEY_ALIAS = "defthand_mcp_credentials_v1"

        /** 加密变换。 */
        const val TRANSFORMATION = "AES/GCM/NoPadding"

        /** GCM IV 字节数。 */
        const val GCM_IV_BYTES = 12

        /** GCM 认证标签位数。 */
        const val GCM_TAG_BITS = 128

        /** 串行化 Keystore 与偏好读写的锁。 */
        val lock = Any()
    }
}
