package com.joker.defthand.feature.record.impl.service

import com.joker.defthand.core.permission.Capability
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepType
import kotlin.test.assertEquals
import org.junit.Test

/** 宏步骤与节点通道的授权组合测试。 */
class RecordPlaybackPermissionsTest {
    /** 每种步骤都需要高级权限与悬浮窗，只有文字输入依赖节点服务。 */
    @Test
    fun permissionsByStepAndChannel() {
        val base = setOf(Capability.PRIVILEGE, Capability.OVERLAY)
        for (type in RecordStepType.entries) {
            val steps = listOf(RecordStep(RecordStepType.CLICK, 0f, 0f), RecordStep(type, 1f, 1f))
            val macro = RecordMacro("id", "测试", "category", steps = steps)
            assertEquals(base, macro.playbackPermissions(true).paths.single())
            val expected = if (type == RecordStepType.INPUT) base + Capability.A11Y else base
            assertEquals(expected, macro.playbackPermissions(false).paths.single())
        }
    }
}
