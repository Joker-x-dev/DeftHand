package com.joker.defthand.feature.voicecontrol.impl.data

import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 语音操控偏好仓库测试。
 *
 * 使用内存数据源锁定默认值与写回行为，确保操作反馈默认开启且各偏好互不覆盖。
 */
class VoiceControlPreferencesRepositoryImplTest {

    /** 测试用内存数据源。 */
    private class FakeStoreDataSource(
        initial: VoiceControlPreferences = VoiceControlPreferences(),
    ) : VoiceControlStoreDataSource {
        var current: VoiceControlPreferences = initial

        override fun readPreferences(): VoiceControlPreferences = current

        override fun writePipEnabled(enabled: Boolean) {
            current = current.copy(pipEnabled = enabled)
        }

        override fun writeTargetAppPackage(packageName: String) {
            current = current.copy(targetAppPackage = packageName)
        }

        override fun writeManualOperateEnabled(enabled: Boolean) {
            current = current.copy(manualOperateEnabled = enabled)
        }

        override fun writeFeedbackEnabled(enabled: Boolean) {
            current = current.copy(feedbackEnabled = enabled)
        }
    }

    @Test
    fun `默认偏好应为小窗关闭且操作反馈开启`() {
        val repository = VoiceControlPreferencesRepositoryImpl(FakeStoreDataSource())
        val preferences = repository.preferences.value
        assertFalse(preferences.pipEnabled)
        assertFalse(preferences.manualOperateEnabled)
        assertTrue(preferences.feedbackEnabled)
        assertEquals("", preferences.targetAppPackage)
    }

    @Test
    fun `写入偏好应落盘并更新状态流`() {
        val dataSource = FakeStoreDataSource()
        val repository = VoiceControlPreferencesRepositoryImpl(dataSource)

        repository.setPipEnabled(true)
        repository.setTargetApp("com.android.notes")
        repository.setManualOperateEnabled(true)
        repository.setFeedbackEnabled(false)

        val preferences = repository.preferences.value
        assertTrue(preferences.pipEnabled)
        assertEquals("com.android.notes", preferences.targetAppPackage)
        assertTrue(preferences.manualOperateEnabled)
        assertFalse(preferences.feedbackEnabled)
        assertEquals(preferences, dataSource.current)
    }
}
