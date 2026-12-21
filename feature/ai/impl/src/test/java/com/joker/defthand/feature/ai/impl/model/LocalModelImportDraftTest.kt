package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.ModelBackend
import kotlin.test.Test
import kotlin.test.assertEquals

/** 模型导入的兼容后端约束与草稿隔离。 */
class LocalModelImportDraftTest {
    /** 最后一个加速器不能取消，允许双选及切换为仅 CPU。 */
    @Test
    fun alwaysKeepsOneBackend() {
        val initial = LocalModelImportDraft("")
        assertEquals(initial, initial.select(ModelBackend.GPU, false))
        val both = initial.select(ModelBackend.CPU, true)
        assertEquals(setOf(ModelBackend.GPU, ModelBackend.CPU), both.accelerators)
        val cpu = both.select(ModelBackend.GPU, false)
        assertEquals(setOf(ModelBackend.CPU), cpu.accelerators)
        assertEquals(cpu, cpu.select(ModelBackend.CPU, false))
        assertEquals(setOf(ModelBackend.GPU), initial.accelerators)
    }
}
