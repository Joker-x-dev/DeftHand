package com.joker.defthand.feature.ai.impl.runtime.agent.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.datastore.ProviderCredentialCodec
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthException
import com.joker.defthand.feature.ai.api.model.agent.ProviderCredential
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 订阅凭据存储契约。
 *
 * 凭据只由认证会话读写，不进入供应商配置 JSON 与模型配置；写入与读取失败抛出 [ProviderAuthException]。
 */
internal interface ProviderCredentialStorage {
    /**
     * 读取连接的订阅凭据。
     *
     * @param providerId 连接标识
     * @return 凭据，不存在时为 null
     */
    fun read(providerId: String): ProviderCredential?

    /**
     * 写入连接的订阅凭据。
     *
     * @param providerId 连接标识
     * @param credential 凭据
     */
    fun write(providerId: String, credential: ProviderCredential)

    /**
     * 删除连接的订阅凭据。
     *
     * @param providerId 连接标识
     */
    fun delete(providerId: String)
}

/**
 * 基于 Android Keystore AES-GCM 的订阅凭据存储。
 *
 * 每个连接的凭据单独以 AES/GCM 加密后存入应用私有 SharedPreferences，密钥由 Android Keystore
 * 持有且不可导出；密文携带随机 IV。密钥失效时读取抛出重新登录错误，不静默丢弃旧配置。
 */
internal class KeystoreCredentialStorage(
    private val prefsName: String = "ai_provider_credentials",
) : ProviderCredentialStorage {

    private fun prefs() = AppRuntimeContext.application
        .getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun read(providerId: String): ProviderCredential? {
        val raw = prefs().getString(providerId, null) ?: return null
        return try {
            val parts = raw.split(':')
            if (parts.size != 2) throw IllegalArgumentException("invalid envelope")
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(cipherText).toString(Charsets.UTF_8)
            ProviderCredentialCodec.decodeOrNull(plain)
                ?: throw IllegalArgumentException("invalid payload")
        } catch (failure: Exception) {
            throw ProviderAuthException("oauth_credential_unavailable", "订阅凭据无法读取，请重新登录服务商账号")
        }
    }

    override fun write(providerId: String, credential: ProviderCredential) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val encrypted = cipher.doFinal(ProviderCredentialCodec.encode(credential).toByteArray(Charsets.UTF_8))
            val envelope = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs().edit().putString(providerId, envelope).commit().let { if (!it) error("write failed") }
        }.getOrElse { throw ProviderAuthException("oauth_credential_write_failed", "订阅凭据保存失败，请重试") }
    }

    override fun delete(providerId: String) {
        prefs().edit().remove(providerId).commit()
    }

    private companion object {
        /** Android Keystore 实例名。 */
        const val ANDROID_KEYSTORE = "AndroidKeyStore"

        /** AES-GCM 密钥别名。 */
        const val KEY_ALIAS = "ai_provider_credentials_key"

        /** 加密变换。 */
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/**
 * 进程内凭据存储，用于单元测试与无持久化环境。
 */
internal class InMemoryCredentialStorage : ProviderCredentialStorage {
    /** 凭据表。 */
    private val values = mutableMapOf<String, ProviderCredential>()

    override fun read(providerId: String): ProviderCredential? = values[providerId]

    override fun write(providerId: String, credential: ProviderCredential) {
        values[providerId] = credential
    }

    override fun delete(providerId: String) {
        values.remove(providerId)
    }
}

/**
 * 打开订阅账号的浏览器授权或管理页面。
 *
 * @param url 官方 HTTPS 地址
 * @return 无法打开时的说明文本，成功时为 null
 */
internal fun openProviderAccountLink(url: String): String? {
    val context = AppRuntimeContext.applicationOrNull ?: return "当前环境无法打开浏览器"
    return try {
        context.startActivity(
            android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(url),
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        null
    } catch (_: android.content.ActivityNotFoundException) {
        "没有可用的浏览器"
    } catch (_: SecurityException) {
        "无法打开浏览器"
    }
}
