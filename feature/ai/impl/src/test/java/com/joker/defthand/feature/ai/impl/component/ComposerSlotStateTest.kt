package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 输入行两端槽位状态测试。
 *
 * 状态表：空闲无内容为「加号 + 麦克风」，有可发送内容为「加号 + 发送」，
 * 对话运行中为「加号 + 停止对话」，录音中为「取消 + 停止录音」；
 * 录音优先于运行阶段与输入内容，录音态不会映射出发送按钮。
 *
 * @author Joker.X
 */
class ComposerSlotStateTest {

    /** 构造指定状态下的两端槽位。 */
    private fun state(
        recording: Boolean = false,
        phase: AgentRunPhase = AgentRunPhase.IDLE,
        hasContent: Boolean = false,
    ): ComposerSlotState = composerSlotState(
        recording = recording,
        runControls = AiRunControls(phase = phase),
        hasContent = hasContent,
    )

    @Test
    fun idleWithoutContentShowsAddAndVoice() {
        val slot = state()

        assertEquals(ComposerLeadingAction.ADD, slot.leading)
        assertEquals(ComposerSlotAction.VOICE, slot.trailing)
    }

    @Test
    fun idleWithContentShowsAddAndSend() {
        val slot = state(hasContent = true)

        assertEquals(ComposerLeadingAction.ADD, slot.leading)
        assertEquals(ComposerSlotAction.SEND, slot.trailing)
    }

    @Test
    fun runningShowsAddAndStopRun() {
        listOf(false, true).forEach { hasContent ->
            val slot = state(phase = AgentRunPhase.RUNNING, hasContent = hasContent)

            assertEquals(ComposerLeadingAction.ADD, slot.leading)
            assertEquals(ComposerSlotAction.STOP_RUN, slot.trailing)
        }
    }

    @Test
    fun pausedAndAwaitingApprovalKeepStopRun() {
        listOf(AgentRunPhase.PAUSED, AgentRunPhase.AWAITING_APPROVAL).forEach { phase ->
            assertEquals(phase.name, ComposerSlotAction.STOP_RUN, state(phase = phase).trailing)
        }
    }

    @Test
    fun completedAndCancelledWithoutContentShowVoice() {
        listOf(AgentRunPhase.COMPLETED, AgentRunPhase.CANCELLED).forEach { phase ->
            val slot = state(phase = phase)

            assertEquals(phase.name, ComposerLeadingAction.ADD, slot.leading)
            assertEquals(phase.name, ComposerSlotAction.VOICE, slot.trailing)
        }
    }

    @Test
    fun completedWithContentShowsSend() {
        assertEquals(
            ComposerSlotAction.SEND,
            state(phase = AgentRunPhase.COMPLETED, hasContent = true).trailing,
        )
    }

    @Test
    fun recordingShowsCancelAndStopRecord() {
        val slot = state(recording = true)

        assertEquals(ComposerLeadingAction.CANCEL_RECORD, slot.leading)
        assertEquals(ComposerSlotAction.STOP_RECORD, slot.trailing)
    }

    @Test
    fun recordingTakesPriorityOverRunningAndContent() {
        val slot = state(recording = true, phase = AgentRunPhase.RUNNING, hasContent = true)

        assertEquals(ComposerLeadingAction.CANCEL_RECORD, slot.leading)
        assertEquals(ComposerSlotAction.STOP_RECORD, slot.trailing)
    }

    @Test
    fun recordingNeverShowsSend() {
        AgentRunPhase.entries.forEach { phase ->
            listOf(false, true).forEach { hasContent ->
                val slot = state(recording = true, phase = phase, hasContent = hasContent)

                assertNotEquals(slot.trailing, ComposerSlotAction.SEND)
            }
        }
    }

    @Test
    fun stopRecordingIsNotStopConversation() {
        // 两个停止按钮语义不同：图标与配色由语义决定，停止录音不会映射成停止对话。
        assertNotEquals(ComposerSlotAction.STOP_RECORD, ComposerSlotAction.STOP_RUN)
        assertEquals(ComposerSlotAction.STOP_RECORD, state(recording = true).trailing)
        assertEquals(ComposerSlotAction.STOP_RUN, state(phase = AgentRunPhase.RUNNING).trailing)
    }

    @Test
    fun everyCombinationMapsToExactlyOneState() {
        // 任何组合都只有一组确定的左右槽位，界面不需要第二套按钮。
        AgentRunPhase.entries.forEach { phase ->
            listOf(false, true).forEach { hasContent ->
                listOf(false, true).forEach { recording ->
                    val slot = state(recording = recording, phase = phase, hasContent = hasContent)

                    assertTrue(slot.leading in ComposerLeadingAction.entries)
                    assertTrue(slot.trailing in ComposerSlotAction.entries)
                }
            }
        }
    }
}
