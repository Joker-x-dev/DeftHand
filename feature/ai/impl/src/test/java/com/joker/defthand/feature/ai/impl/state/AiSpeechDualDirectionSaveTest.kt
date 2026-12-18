package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiQwenSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.api.repository.AiSpeechCredentialsRepository
import com.joker.defthand.feature.ai.api.repository.AiSpeechSettingsRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * 语音双方向独立保存测试。
 *
 * 识别页与播报页同时持有旧草稿时，先保存一页再保存另一页，只覆盖各自方向的字段与凭据；
 * 同方向内的清空与切换则完整生效。
 *
 * @author Joker.X
 */
class AiSpeechDualDirectionSaveTest {

    /** 先保存识别草稿再保存播报旧草稿，播报保存不覆盖识别开关、语言、OSS 与识别凭据。 */
    @Test
    fun `播报旧草稿保存不覆盖已保存的识别配置`() = runBlocking {
        val harness = SaveHarness()
        val inputDraft = harness.inputDraft()
        val outputDraft = harness.outputDraft()

        val inputResult = harness.persist(AiSpeechEditDirection.RECOGNITION, inputDraft, harness.inputCredentials())
        assertTrue(inputResult.isSuccess)

        val outputResult = harness.persist(AiSpeechEditDirection.SYNTHESIS, outputDraft, harness.outputCredentials())
        assertTrue(outputResult.isSuccess)

        val mergedSettings = harness.settingsState.settings.value
        assertEquals(true, mergedSettings.recognitionEnabled)
        assertEquals(AiAsrProvider.QWEN_REALTIME, mergedSettings.asrProvider)
        assertEquals("zh", mergedSettings.language)
        assertEquals(true, mergedSettings.autoSendOnPause)
        assertEquals(3_000, mergedSettings.autoSendSilenceMs)
        assertEquals("defthand-audio", mergedSettings.oss.bucket)
        assertEquals(AiTtsProvider.QWEN, mergedSettings.ttsProvider)
        assertEquals("Serena", mergedSettings.qwen.voice)
        assertEquals(true, mergedSettings.autoSpeak)
        assertEquals(true, mergedSettings.chatAutoSpeak)
        assertEquals(1.5f, mergedSettings.speechRate)

        val mergedCredentials = harness.credentialsState.credentials.value
        assertEquals("asr-key", mergedCredentials.qwenAsr)
        assertEquals("tts-key", mergedCredentials.qwenTts)
        assertEquals("oss-id", mergedCredentials.ossAccessKeyId)
        assertEquals("oss-secret", mergedCredentials.ossAccessKeySecret)

        // 持久化数据源与运行时内存状态保持同一份合并结果。
        assertEquals(mergedSettings, harness.settingsSource.stored)
        assertEquals(mergedCredentials, harness.credentialsSource.stored)
        assertEquals(2, harness.settingsSource.writes)
        assertEquals(2, harness.credentialsSource.writes)
    }

    /** 先保存播报草稿再保存识别旧草稿，识别保存不覆盖已保存的播报配置与凭据。 */
    @Test
    fun `识别旧草稿保存不覆盖已保存的播报配置`() = runBlocking {
        val harness = SaveHarness()
        val inputDraft = harness.inputDraft()
        val outputDraft = harness.outputDraft()

        assertTrue(harness.persist(AiSpeechEditDirection.SYNTHESIS, outputDraft, harness.outputCredentials()).isSuccess)
        assertTrue(harness.persist(AiSpeechEditDirection.RECOGNITION, inputDraft, harness.inputCredentials()).isSuccess)

        val mergedSettings = harness.settingsState.settings.value
        assertEquals(AiTtsProvider.QWEN, mergedSettings.ttsProvider)
        assertEquals("Serena", mergedSettings.qwen.voice)
        assertEquals(true, mergedSettings.autoSpeak)
        assertEquals(true, mergedSettings.chatAutoSpeak)
        assertEquals(1.5f, mergedSettings.speechRate)
        assertEquals(true, mergedSettings.recognitionEnabled)
        assertEquals(AiAsrProvider.QWEN_REALTIME, mergedSettings.asrProvider)
        assertEquals("defthand-audio", mergedSettings.oss.bucket)

        val mergedCredentials = harness.credentialsState.credentials.value
        assertEquals("tts-key", mergedCredentials.qwenTts)
        assertEquals("asr-key", mergedCredentials.qwenAsr)
        assertEquals("oss-secret", mergedCredentials.ossAccessKeySecret)
        assertEquals(mergedSettings, harness.settingsSource.stored)
        assertEquals(mergedCredentials, harness.credentialsSource.stored)
    }

    /** OSS 独立页保存后，识别页携带旧草稿保存时同步最新 OSS 配置与 AccessKey，不回退独立页结果。 */
    @Test
    fun `识别草稿保存不回退独立页保存的 OSS 配置`() = runBlocking {
        val harness = SaveHarness()
        val inputDraft = harness.inputDraft()
        val inputCredentials = harness.inputCredentials()
        val savedOss = AiSpeechOssConfig(region = "cn-shanghai", bucket = "oss-from-page", prefix = "recordings/")
        assertTrue(harness.settingsState.updateAndSave { current -> current.copy(oss = savedOss) }.isSuccess)
        assertTrue(
            harness.credentialsState.updateAndSave { current ->
                current.copy(ossAccessKeyId = "page-id", ossAccessKeySecret = "page-secret")
            }.isSuccess,
        )

        val syncedSettings = syncSpeechOssDraft(inputDraft, inputDraft, harness.settingsState.settings.value)
        val syncedCredentials = syncSpeechOssCredentialsDraft(
            inputCredentials,
            inputCredentials,
            harness.credentialsState.credentials.value,
        )
        val saved = persistSpeechDraft(
            harness.settingsState,
            harness.credentialsState,
            AiSpeechEditDirection.RECOGNITION,
            requireNotNull(syncedSettings).first,
            requireNotNull(syncedCredentials).first,
        )

        assertTrue(saved.isSuccess)
        assertEquals(savedOss, harness.settingsState.settings.value.oss)
        assertEquals(savedOss, harness.settingsSource.stored?.oss)
        assertEquals("page-id", harness.credentialsState.credentials.value.ossAccessKeyId)
        assertEquals("page-secret", harness.credentialsSource.stored.ossAccessKeySecret)
        assertEquals("asr-key", harness.credentialsState.credentials.value.qwenAsr)
    }

    /** 当前页已编辑 OSS 字段时，外部保存结果不覆盖页面草稿。 */
    @Test
    fun `草稿内 OSS 有修改时不同步外部值`() {
        val baseline = AiSpeechSettings()
        val draftSettings = baseline.copy(oss = baseline.oss.copy(bucket = "draft-bucket"))
        val savedSettings = baseline.copy(oss = AiSpeechOssConfig(bucket = "saved-bucket"))
        assertNull(syncSpeechOssDraft(baseline, draftSettings, savedSettings))

        val baselineCredentials = AiSpeechCredentials()
        val draftCredentials = baselineCredentials.copy(ossAccessKeyId = "draft-id")
        val savedCredentials = baselineCredentials.copy(ossAccessKeyId = "saved-id")
        assertNull(syncSpeechOssCredentialsDraft(baselineCredentials, draftCredentials, savedCredentials))
    }

    /** 同一方向内的切换与清空完整生效，另一方向字段与凭据不受影响。 */
    @Test
    fun `同方向覆盖独立生效`() = runBlocking {
        val harness = SaveHarness()
        assertTrue(harness.persist(AiSpeechEditDirection.RECOGNITION, harness.inputDraft(), harness.inputCredentials()).isSuccess)
        assertTrue(harness.persist(AiSpeechEditDirection.SYNTHESIS, harness.outputDraft(), harness.outputCredentials()).isSuccess)

        val base = harness.settingsState.settings.value
        val switched = base.copy(
            ttsProvider = AiTtsProvider.GEMINI,
            qwen = AiQwenSpeechConfig(voice = "changed"),
            autoSpeak = false,
        )
        // 播报方向清空独立凭据，应覆盖该方向旧值，但不能影响识别凭据。
        val clearedCredentials = harness.credentialsState.credentials.value.copy(qwenTts = "")
        assertTrue(harness.persist(AiSpeechEditDirection.SYNTHESIS, switched, clearedCredentials).isSuccess)

        val merged = harness.settingsState.settings.value
        assertEquals(AiTtsProvider.GEMINI, merged.ttsProvider)
        assertEquals(false, merged.autoSpeak)
        assertEquals(true, merged.chatAutoSpeak)
        assertEquals("zh", merged.language)
        assertEquals(AiAsrProvider.QWEN_REALTIME, merged.asrProvider)
        assertEquals("", harness.credentialsState.credentials.value.qwenTts)
        assertEquals("asr-key", harness.credentialsState.credentials.value.qwenAsr)
        assertFalse(harness.credentialsState.credentials.value.ossAccessKeySecret.isBlank())
    }

    /** 设置写入失败时不写入凭据，也不替换运行时已保存值。 */
    @Test
    fun `设置写入失败不修改凭据`() = runBlocking {
        val harness = SaveHarness()
        harness.settingsSource.failNext = true
        val beforeSettings = harness.settingsState.settings.value
        val beforeCredentials = harness.credentialsState.credentials.value

        val result = harness.persist(AiSpeechEditDirection.SYNTHESIS, harness.outputDraft(), harness.outputCredentials())

        assertTrue(result.isFailure)
        assertEquals(beforeSettings, harness.settingsState.settings.value)
        assertEquals(beforeCredentials, harness.credentialsState.credentials.value)
        assertEquals(null, harness.credentialsSource.stored.takeIf { it != AiSpeechCredentials() })
        assertEquals(0, harness.credentialsSource.writes)
    }

    /** 两方向顺序保存后的设置与凭据与纯合并结果一致。 */
    @Test
    fun `合并函数字段归属`() {
        val initial = AiSpeechSettings()
        val input = initial.copy(
            recognitionEnabled = true,
            asrProvider = AiAsrProvider.QWEN_FILE,
            oss = AiSpeechOssConfig(bucket = "bucket"),
            language = "en",
        )
        val output = initial.copy(
            ttsProvider = AiTtsProvider.DEEPSEEK,
            deepseekTts = com.joker.defthand.feature.ai.api.datastore.AiDeepSeekTtsConfig(voice = "tide"),
            chatAutoSpeak = true,
        )
        val merged = initial.mergeRecognitionDraft(input).mergeSynthesisDraft(output)
        assertEquals(true, merged.recognitionEnabled)
        assertEquals(AiAsrProvider.QWEN_FILE, merged.asrProvider)
        assertEquals("bucket", merged.oss.bucket)
        assertEquals("en", merged.language)
        assertEquals(AiTtsProvider.DEEPSEEK, merged.ttsProvider)
        assertEquals("tide", merged.deepseekTts.voice)
        assertEquals(true, merged.chatAutoSpeak)
        // 只合并播报方向时，识别方向字段与 OSS 配置保持原值。
        val synthesisOnly = initial.mergeSynthesisDraft(output)
        assertFalse(synthesisOnly.recognitionEnabled)
        assertEquals(AiAsrProvider.SYSTEM, synthesisOnly.asrProvider)
        assertEquals("", synthesisOnly.language)
        assertEquals("", synthesisOnly.oss.bucket)
        assertEquals(AiTtsProvider.DEEPSEEK, synthesisOnly.ttsProvider)
        // 只合并识别方向时，播报方向字段保持原值。
        val recognitionOnly = initial.mergeRecognitionDraft(input)
        assertEquals(AiTtsProvider.SYSTEM, recognitionOnly.ttsProvider)
        assertEquals(false, recognitionOnly.chatAutoSpeak)
        assertEquals("Cherry", recognitionOnly.qwen.voice)
        assertTrue(recognitionOnly.openaiTts.model.isNotBlank())
    }
}

/**
 * 保存测试夹具。
 *
 * 以内存数据源构造真实状态持有者，模拟识别页与播报页各持有一份初始草稿的场景。
 */
private class SaveHarness {

    /** 内存设置数据源。 */
    val settingsSource = FakeSettingsDataSource()

    /** 内存凭据数据源。 */
    val credentialsSource = FakeCredentialsDataSource()

    /** 测试作用域，使用立即调度保证初始水合同步完成。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    /** 真实语音设置状态。 */
    val settingsState = AiSpeechSettingsState(AiSpeechSettingsRepository(settingsSource), scope)

    /** 真实语音凭据状态。 */
    val credentialsState = AiSpeechCredentialsState(AiSpeechCredentialsRepository(credentialsSource), scope)

    /**
     * 等待两侧初始水合完成。
     */
    suspend fun awaitLoaded() {
        settingsState.awaitLoaded()
        credentialsState.awaitLoaded()
    }

    /**
     * 执行一次按方向合并的保存。
     *
     * @param direction 编辑方向
     * @param settings 页面设置草稿
     * @param credentials 页面凭据草稿
     * @return 保存结果
     */
    suspend fun persist(
        direction: AiSpeechEditDirection,
        settings: AiSpeechSettings,
        credentials: AiSpeechCredentials,
    ): Result<Pair<AiSpeechSettings, AiSpeechCredentials>> {
        awaitLoaded()
        return persistSpeechDraft(settingsState, credentialsState, direction, settings, credentials)
    }

    /**
     * 识别页初始草稿。
     *
     * @return 识别方向草稿设置
     */
    fun inputDraft(): AiSpeechSettings = settingsState.settings.value.copy(
        recognitionEnabled = true,
        asrProvider = AiAsrProvider.QWEN_REALTIME,
        qwenAsr = AiQwenSpeechConfig(baseUrl = "https://asr.example.com"),
        language = "zh",
        autoSendOnPause = true,
        autoSendSilenceMs = 3_000,
        oss = AiSpeechOssConfig(region = "cn-beijing", bucket = "defthand-audio", prefix = "speech/"),
    )

    /**
     * 识别页初始凭据草稿。
     *
     * @return 凭据草稿
     */
    fun inputCredentials(): AiSpeechCredentials = credentialsState.credentials.value.copy(
        qwenAsr = "asr-key",
        ossAccessKeyId = "oss-id",
        ossAccessKeySecret = "oss-secret",
    )

    /**
     * 播报页初始草稿。
     *
     * @return 播报方向草稿设置
     */
    fun outputDraft(): AiSpeechSettings = settingsState.settings.value.copy(
        ttsProvider = AiTtsProvider.QWEN,
        qwen = AiQwenSpeechConfig(voice = "Serena"),
        autoSpeak = true,
        chatAutoSpeak = true,
        speechRate = 1.5f,
    )

    /**
     * 播报页初始凭据草稿。
     *
     * @return 凭据草稿
     */
    fun outputCredentials(): AiSpeechCredentials = credentialsState.credentials.value.copy(qwenTts = "tts-key")
}

/**
 * 内存语音设置数据源。
 */
private class FakeSettingsDataSource : AiSpeechSettingsStoreDataSource {

    /** 最近一次成功写入的设置。 */
    var stored: AiSpeechSettings? = null

    /** 成功写入次数。 */
    var writes: Int = 0

    /** 下一次写入是否失败。 */
    var failNext: Boolean = false

    override suspend fun readSettings(): AiSpeechSettings? = stored

    override suspend fun writeSettings(settings: AiSpeechSettings): Result<Unit> {
        if (failNext) {
            failNext = false
            return Result.failure(IllegalStateException("write_failed"))
        }
        stored = settings
        writes++
        return Result.success(Unit)
    }
}

/**
 * 内存语音凭据数据源。
 */
private class FakeCredentialsDataSource : AiSpeechCredentialsStoreDataSource {

    /** 最近一次成功写入的凭据。 */
    var stored: AiSpeechCredentials = AiSpeechCredentials()

    /** 成功写入次数。 */
    var writes: Int = 0

    override suspend fun readCredentials(): AiSpeechCredentials? = stored

    override suspend fun writeCredentials(credentials: AiSpeechCredentials): Result<Unit> {
        stored = credentials
        writes++
        return Result.success(Unit)
    }
}
