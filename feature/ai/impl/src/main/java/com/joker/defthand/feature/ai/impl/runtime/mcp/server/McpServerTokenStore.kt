package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.joker.defthand.core.foundation.util.log.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 本地 MCP 服务访问令牌的密文存储。
 *
 * 令牌以 Android Keystore 中的 AES-GCM 密钥加密后写入应用私有偏好；偏好文件只保存初始化向量与密文，
 * 明文令牌不落盘。密钥不可用或密文损坏时按未保存处理，由调用方重新生成令牌。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
@Singleton
internal class McpServerTokenStore @Inject constructor(
    @param:ApplicationContext context: Context,
) {

    /** 应用私有的令牌密文偏好。 */
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /**
     * 读取并解密已保存的访问令牌。
     *
     * @return 明文令牌，未保存或无法解密时为 null
     */
    fun readToken(): String? {
        val stored = preferences.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val combined = Base64.decode(stored, Base64.NO_WRAP)
            require(combined.size > IV_BYTES) { "invalid token payload" }
            val iv = combined.copyOfRange(0, IV_BYTES)
            val ciphertext = combined.copyOfRange(IV_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, loadOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.onFailure { failure ->
            // 只记录异常类型，避免密文或密钥材料进入日志
            AppLogger.d("本地 MCP 令牌解密失败", "type=" + failure.javaClass.simpleName)
        }.getOrNull()
    }

    /**
     * 加密保存访问令牌。
     *
     * @param token 明文访问令牌
     * @return 保存成功时为 true；Keystore 不可用时为 false，不回落明文存储
     */
    fun writeToken(token: String): Boolean = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, loadOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + encrypted
        preferences.edit().putString(KEY_TOKEN, Base64.encodeToString(combined, Base64.NO_WRAP)).commit()
    }.onFailure { failure ->
        AppLogger.d("本地 MCP 令牌加密失败", "type=" + failure.javaClass.simpleName)
    }.getOrDefault(false)

    /**
     * 读取或创建 Keystore 中的 AES 密钥。
     *
     * @return 用于令牌加解密的密钥
     */
    private fun loadOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { entry -> return entry.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        /** 令牌密文偏好文件名。 */
        const val PREFERENCES_NAME = "defthand_mcp_server_host"
        /** 密文存储键。 */
        const val KEY_TOKEN = "token_cipher"
        /** Keystore 提供方。 */
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        /** 令牌加密密钥别名。 */
        const val KEY_ALIAS = "defthand_mcp_server_host_token"
        /** 加密算法与分组模式。 */
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        /** 密钥位数。 */
        const val KEY_BITS = 256
        /** GCM 初始化向量字节数。 */
        const val IV_BYTES = 12
        /** GCM 认证标签位数。 */
        const val TAG_BITS = 128
    }
}
