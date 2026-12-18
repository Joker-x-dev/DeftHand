package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.viewmodel.ScheduledTaskEditorViewModel
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 定时任务编辑模式解析测试。
 *
 * 覆盖已有任务编辑、空白新建与模板新建三种入口的标题模式，以及 ViewModel 键对导航参数的区分。
 */
class ScheduledTaskEditorModeTest {

    @Test
    fun `已有任务标识进入编辑模式`() {
        val mode = ScheduledTaskEditorMode.fromTaskId("task-1")

        assertEquals(ScheduledTaskEditorMode.Edit, mode)
        assertTrue(mode.isEditing)
    }

    @Test
    fun `空白新建与模板新建均不进入编辑模式`() {
        val blank = ScheduledTaskEditorMode.fromTaskId(AiRoutes.ScheduledTaskEditor().taskId)
        val preset = ScheduledTaskEditorMode.fromTaskId(AiRoutes.ScheduledTaskEditor(presetId = "morning_digest").taskId)

        assertEquals(ScheduledTaskEditorMode.Create, blank)
        assertEquals(ScheduledTaskEditorMode.Create, preset)
        assertFalse(blank.isEditing)
        assertFalse(preset.isEditing)
    }

    @Test
    fun `空白任务标识按新建处理`() {
        val mode = ScheduledTaskEditorMode.fromTaskId("   ")

        assertEquals(ScheduledTaskEditorMode.Create, mode)
        assertFalse(mode.isEditing)
    }

    @Test
    fun `ViewModel键区分新建模板与不同任务编辑`() {
        val blank = ScheduledTaskEditorViewModel.viewModelKey(AiRoutes.ScheduledTaskEditor())
        val preset = ScheduledTaskEditorViewModel.viewModelKey(AiRoutes.ScheduledTaskEditor(presetId = "morning_digest"))
        val firstTask = ScheduledTaskEditorViewModel.viewModelKey(AiRoutes.ScheduledTaskEditor(taskId = "task-1"))
        val secondTask = ScheduledTaskEditorViewModel.viewModelKey(AiRoutes.ScheduledTaskEditor(taskId = "task-2"))

        assertNotEquals(blank, preset)
        assertNotEquals(blank, firstTask)
        assertNotEquals(preset, firstTask)
        assertNotEquals(firstTask, secondTask)
        assertEquals(firstTask, ScheduledTaskEditorViewModel.viewModelKey(AiRoutes.ScheduledTaskEditor(taskId = "task-1")))
    }
}
