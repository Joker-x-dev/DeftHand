package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsUnavailable
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** 验证各渠道默认值与表单校验使用相同的运行时配置。 */
class ImageGenFormTest {
    /** 模型和地址支持默认值，只有启用中的渠道要求有效凭据。 */
    @Test
    fun defaultsAndDisabledChannels() {
        ImageGenBackend.entries.forEach { backend ->
            val config = ImageGenSettingsRepository.resolveRuntimeConfigPure(
                ImageGenSettings(enabled = true, backend = backend), ImageGenCredentials(), emptyList(),
            )
            assertEquals(listOf(ImageGenField.Key), imageGenErrors(config).keys.toList())
            assertTrue(imageGenErrors(config.copy(apiKey = "sample")).isEmpty())
            assertTrue(imageGenErrors(config.copy(enabled = false, baseUrl = "bad")).isEmpty())
        }
    }

    /** 关联地址和密钥同时无效时收集全部错误。 */
    @Test
    fun collectsEveryErrorInOrder() {
        val config = ImageGenSettingsRepository.resolveRuntimeConfigPure(
            ImageGenSettings(enabled = true), ImageGenCredentials(), emptyList(),
        )
        val errors = imageGenErrors(config.copy(model = "", baseUrl = "bad"))
        assertEquals(listOf(ImageGenField.Model, ImageGenField.Endpoint, ImageGenField.Key), errors.keys.toList())
    }

    /** 凭据读取失败时，两项存储均不得写入。 */
    @Test
    fun unreadableCredentialsPreventWrites() {
        runBlocking {
            assertFailsWith<ImageGenCredentialsUnavailable> {
                saveImageGenDraft(
                    credentials = ImageGenCredentials(),
                    read = { throw ImageGenCredentialsUnavailable() },
                    write = { error("不应覆盖凭据") },
                    saveSettings = { error("不应写入设置") },
                )
            }
        }
    }

    /** 偏好提交失败后恢复所有渠道的凭据。 */
    @Test
    fun failedSettingsRestoreAllCredentials() {
        val original = ImageGenCredentials(geminiApiKey = "first", openAiApiKey = "second")
        val updated = original.copy(openAiApiKey = "changed")
        val writes = mutableListOf<ImageGenCredentials>()
        runBlocking {
            assertFailsWith<IllegalStateException> {
                saveImageGenDraft(
                    credentials = updated,
                    read = { original },
                    write = {
                        writes.add(it)
                        Result.success(Unit)
                    },
                    saveSettings = { error("模拟设置写入失败") },
                )
            }
        }
        assertEquals(listOf(updated, original), writes)
    }
}
