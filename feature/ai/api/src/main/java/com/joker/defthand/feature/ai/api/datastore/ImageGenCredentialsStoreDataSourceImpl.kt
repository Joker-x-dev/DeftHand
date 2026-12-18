package com.joker.defthand.feature.ai.api.datastore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 基于 AndroidKeyStore AES-GCM 的 AI 生图凭据数据源。
 *
 * 密文保存在独立的 SharedPreferences 中，普通设置存储与导出内容不包含密钥明文。
 *
 * @param context 应用上下文，用于访问私有偏好存储与密钥库
 * @author Joker.X
 */
internal class ImageGenCredentialsStoreDataSourceImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ImageGenCredentialsStoreDataSource {

    override suspend fun readCredentials(): ImageGenCredentials = withContext(Dispatchers.IO) {
        val encoded = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CREDENTIALS, null) ?: return@withContext ImageGenCredentials()
        try {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            require(bytes.size > IV_LENGTH)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_LENGTH))
            val plain = cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH)
            ImageGenCredentialsCodec.decodeOrNull(plain.toString(Charsets.UTF_8))
                ?: throw IllegalStateException("AI 生图凭据内容损坏")
        } catch (_: Exception) {
            throw ImageGenCredentialsUnavailable()
        }
    }

    override suspend fun writeCredentials(credentials: ImageGenCredentials): Result<Unit> =
        runCatching {
            withContext(Dispatchers.IO) {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey())
                val encrypted = cipher.iv + cipher.doFinal(
                    ImageGenCredentialsCodec.encode(credentials).toByteArray(Charsets.UTF_8),
                )
                val saved = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_CREDENTIALS, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                    .commit()
                check(saved) { "AI 生图凭据保存失败" }
            }
        }

    /**
     * 读取或创建 AES-GCM 密钥。
     *
     * @return 密钥库中的对称密钥
     * @author Joker.X
     */
    @Synchronized
    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    /** 存储与加密常量。 */
    private companion object {
        const val PREFS_NAME = "defthand_image_gen_secrets"
        const val KEY_CREDENTIALS = "credentials"
        const val KEYSTORE_ALIAS = "defthand_image_gen_credentials_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_BITS = 128
    }
}