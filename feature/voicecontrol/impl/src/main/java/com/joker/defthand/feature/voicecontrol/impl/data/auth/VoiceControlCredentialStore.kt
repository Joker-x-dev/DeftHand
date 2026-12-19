package com.joker.defthand.feature.voicecontrol.impl.data.auth

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 语音操控账号凭据存储。
 *
 * 负责加密会话的读写与清除，不向日志或界面暴露令牌内容。
 *
 * @author Joker.X
 */
internal interface VoiceControlCredentialStore {

    /** 读取已保存的登录会话，无会话或解密失败时返回 null。 */
    fun read(): ChatGptAuthSession?

    /** 加密并保存登录会话。 */
    fun write(session: ChatGptAuthSession)

    /** 清除登录会话与本地密钥。 */
    fun clear()
}

/**
 * 基于 AndroidKeyStore 与 MMKV 的凭据存储。
 *
 * 会话 JSON 使用 AES-256-GCM 加密，IV 与密文拼接后以 Base64 存入独立 MMKV 键；
 * 退出登录时同时删除本地密钥，避免旧密文被重新解密。
 *
 * @author Joker.X
 */
@Singleton
internal class AndroidKeystoreCredentialStore @Inject constructor() : VoiceControlCredentialStore {

    private companion object {
        /** MMKV 键名：加密后的会话内容。 */
        const val KEY_SESSION = "voice_control_openai_session"

        /** AndroidKeyStore 中的密钥别名。 */
        const val KEY_ALIAS = "defthand_voice_control_openai"

        /** 加密算法与分组模式。 */
        const val TRANSFORMATION = "AES/GCM/NoPadding"

        /** GCM 认证标签长度。 */
        const val GCM_TAG_BITS = 128

        /** GCM 推荐 IV 长度。 */
        const val GCM_IV_BYTES = 12
    }

    /** 读取并解密会话，损坏数据按未登录处理。 */
    override fun read(): ChatGptAuthSession? = runCatching {
        val encoded = MMKVUtils.getString(KEY_SESSION, "")
        if (encoded.isBlank()) return null
        val data = Base64.decode(encoded, Base64.NO_WRAP)
        if (data.size <= GCM_IV_BYTES) return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            loadOrCreateKey(),
            GCMParameterSpec(GCM_TAG_BITS, data.copyOf(GCM_IV_BYTES)),
        )
        val json = String(cipher.doFinal(data, GCM_IV_BYTES, data.size - GCM_IV_BYTES), Charsets.UTF_8)
        VoiceControlAuthJson.decodeFromString<ChatGptAuthSession>(json)
    }.getOrNull()

    /** 加密会话并写入 MMKV。 */
    override fun write(session: ChatGptAuthSession) {
        val plain = VoiceControlAuthJson.encodeToString(ChatGptAuthSession.serializer(), session).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, loadOrCreateKey())
        val encrypted = cipher.doFinal(plain)
        val combined = cipher.iv + encrypted
        MMKVUtils.putString(KEY_SESSION, Base64.encodeToString(combined, Base64.NO_WRAP))
    }

    /** 删除会话与本地密钥。 */
    override fun clear() {
        MMKVUtils.remove(KEY_SESSION)
        runCatching {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    /** 读取或创建 AES-256-GCM 密钥。 */
    private fun loadOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
