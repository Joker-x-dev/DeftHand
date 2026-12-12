package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.paused

/**
 * 声音、媒体与手电筒执行器测试。
 *
 * 覆盖音量换算与读回、响铃模式写入与勿扰授权重试、媒体会话目标校验、
 * 手电筒读写与读回失败，确认命令类操作不会把「请求已提交」当成「已经生效」。
 *
 * @author Joker.X
 */
class AgentSoundMediaFlashlightToolHandlerTest {

    /** 特权命令执行接口假实现。 */
    private val runner = FakeAgentPrivilegeCommandRunner()

    /** 设备能力读取接口假实现。 */
    private val facts = FakeAgentDeviceFacts()

    /** 音量执行器。 */
    private val volumeHandler = SetVolumeToolHandler(facts)

    /** 声音状态执行器。 */
    private val soundStateHandler = GetSoundStateToolHandler(facts)

    /** 响铃模式执行器。 */
    private val soundModeHandler = SetSoundModeToolHandler(runner, facts)

    /** 媒体执行器。 */
    private val mediaHandler = MediaControlToolHandler(runner, facts)

    /** 手电筒查询执行器。 */
    private val getFlashlightHandler = GetFlashlightToolHandler(facts)

    /** 手电筒设置执行器。 */
    private val setFlashlightHandler = SetFlashlightToolHandler(facts)

    /** 三个音量通道的默认状态。 */
    private fun soundState(mediaLevel: Int) = AgentSoundState(
        ringerMode = AgentAudioContract.RINGER_MODE_NORMAL,
        zenMode = 0,
        streams = mapOf(
            AgentVolumeStream.MEDIA to AgentStreamVolume(mediaLevel, 0, 10),
        ),
    )

    /** 音量按百分比换算为档位并读回。 */
    @Test
    fun `音量按百分比换算档位`() = runBlocking {
        facts.soundStateValue = soundState(mediaLevel = 2)
        val result = volumeHandler.execute(
            buildJsonObject {
                put("stream", "media")
                put("percent", 60)
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf(AgentVolumeStream.MEDIA to 6), facts.appliedVolumes)
        assertEquals("true", result.payload["verified"].toString())
    }

    /** 音量读回档位不一致返回状态未确认。 */
    @Test
    fun `音量读回不一致`() = runBlocking {
        facts.soundStateValue = soundState(mediaLevel = 2)
        facts.streamVolumeResult = false
        val result = volumeHandler.execute(
            buildJsonObject {
                put("stream", "media")
                put("percent", 60)
            },
        )
        assertEquals(AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED, result.codeOrNull())
    }

    /** 音量百分比越界被拒绝。 */
    @Test
    fun `音量百分比越界被拒绝`() = runBlocking {
        val result = volumeHandler.execute(
            buildJsonObject {
                put("stream", "media")
                put("percent", 120)
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(facts.appliedVolumes.isEmpty())
    }

    /** 声音状态返回响铃模式与通道音量。 */
    @Test
    fun `声音状态返回模式与通道`() = runBlocking {
        facts.soundStateValue = soundState(mediaLevel = 5)
        val result = soundStateHandler.execute(buildJsonObject { })
        assertEquals(null, result.codeOrNull())
        assertEquals("normal", result.payload["ringer_mode"].toString().trim('"'))
        assertTrue(result.payload["streams"].toString().contains("\"percent\":50"))
    }

    /** 响铃模式写入并读回。 */
    @Test
    fun `响铃模式写入并读回`() = runBlocking {
        facts.soundStateValue = soundState(mediaLevel = 5)
        val result = soundModeHandler.execute(buildJsonObject { put("mode", "vibrate") })
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf(AgentAudioContract.RINGER_MODE_VIBRATE), facts.appliedRingerModes)
        assertEquals("true", result.payload["verified"].toString())
    }

    /** 响铃模式被拒绝时经特权通道授予勿扰权限后重试。 */
    @Test
    fun `响铃模式被拒绝后授权重试`() = runBlocking {
        facts.soundStateValue = AgentSoundState(
            ringerMode = AgentAudioContract.RINGER_MODE_NORMAL,
            zenMode = 0,
            streams = emptyMap(),
        )
        var attempts = 0
        facts.ringerModeResult = true
        runner.responses = {
            attempts += 1
            FakeAgentPrivilegeCommandRunner.success("")
        }
        // 第一次写入被拒绝，授权后第二次写入成功；用闭包模拟音频服务随授权恢复。
        var writeCount = 0
        val gatedFacts = object : AgentDeviceFacts by facts {
            override fun setRingerMode(ringerMode: Int): Boolean {
                writeCount += 1
                return writeCount > 1
            }

            override fun soundState(): AgentSoundState = AgentSoundState(
                ringerMode = if (writeCount > 1) {
                    AgentAudioContract.RINGER_MODE_SILENT
                } else {
                    AgentAudioContract.RINGER_MODE_NORMAL
                },
                zenMode = 0,
                streams = emptyMap(),
            )
        }
        val handler = SetSoundModeToolHandler(runner, gatedFacts)
        val result = handler.execute(buildJsonObject { put("mode", "silent") })
        assertEquals(null, result.codeOrNull())
        assertEquals(2, writeCount)
        assertEquals("service notification allow_dnd com.example.agent", runner.descriptions()[0])
    }

    /** 响铃模式始终被拒绝时返回明确失败。 */
    @Test
    fun `响铃模式始终被拒绝`() = runBlocking {
        facts.soundStateValue = AgentSoundState(
            ringerMode = AgentAudioContract.RINGER_MODE_NORMAL,
            zenMode = 0,
            streams = emptyMap(),
        )
        facts.ringerModeResult = false
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success(""))
        val result = soundModeHandler.execute(buildJsonObject { put("mode", "silent") })
        assertEquals(AgentToolErrorCodes.ACTION_FAILED, result.codeOrNull())
    }

    /** 没有活动媒体会话时媒体控制失败。 */
    @Test
    fun `没有媒体会话时失败`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("Sessions:\n"))
        val result = mediaHandler.execute(buildJsonObject { put("action", "play_pause") })
        assertEquals(AgentToolErrorCodes.ACTION_FAILED, result.codeOrNull())
        assertTrue(facts.mediaActions.isEmpty())
    }

    /** 有媒体会话时派发按键并读回会话。 */
    @Test
    fun `有媒体会话时派发按键`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("Sessions:\n  MediaSessionRecord{state=playing}\n"),
            FakeAgentPrivilegeCommandRunner.success("Sessions:\n  MediaSessionRecord{state=paused}\n"),
        )
        val result = mediaHandler.execute(buildJsonObject { put("action", "play_pause") })
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf(AgentMediaAction.PLAY_PAUSE), facts.mediaActions)
        assertEquals("true", result.payload["verified"].toString())
        assertEquals("1", result.payload["sessions_after"].toString())
    }

    /** 通道不可用时媒体按键仍派发但标记未验证。 */
    @Test
    fun `通道不可用时媒体控制未验证`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.channelUnavailable())
        val result = mediaHandler.execute(buildJsonObject { put("action", "play") })
        assertEquals(null, result.codeOrNull())
        assertEquals("false", result.payload["verified"].toString())
        assertEquals(1, facts.mediaActions.size)
    }

    /** 手电筒查询返回系统状态。 */
    @Test
    fun `手电筒查询返回状态`() = runBlocking {
        facts.flashlightStateValue = AgentFlashlightState.Reported(true)
        val result = getFlashlightHandler.execute(buildJsonObject { })
        assertEquals(null, result.codeOrNull())
        assertEquals("true", result.payload["enabled"].toString())
    }

    /** 设备没有闪光灯时查询返回设备不支持。 */
    @Test
    fun `没有闪光灯时查询失败`() = runBlocking {
        facts.flashlightStateValue = AgentFlashlightState.Unavailable
        val result = getFlashlightHandler.execute(buildJsonObject { })
        assertEquals(AgentToolErrorCodes.DEVICE_UNSUPPORTED, result.codeOrNull())
    }

    /** 系统拒绝读取手电筒时返回权限错误。 */
    @Test
    fun `手电筒读取被拒绝`() = runBlocking {
        facts.flashlightStateValue = AgentFlashlightState.AccessDenied
        val result = getFlashlightHandler.execute(buildJsonObject { })
        assertEquals(AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED, result.codeOrNull())
    }

    /** 手电筒写入后读回一致返回已验证。 */
    @Test
    fun `手电筒写入读回一致`() = runBlocking {
        facts.flashlightStateValue = AgentFlashlightState.Reported(true)
        val result = setFlashlightHandler.execute(buildJsonObject { put("enabled", true) })
        assertEquals(null, result.codeOrNull())
        assertEquals("false", result.payload["changed"].toString())
        assertTrue(facts.flashlightWrites.isEmpty())
    }

    /** 系统拒绝手电筒控制返回权限错误。 */
    @Test
    fun `手电筒被拒绝返回权限错误`() = runBlocking {
        facts.flashlightStateValue = AgentFlashlightState.Reported(false)
        facts.flashlightWriteValue = AgentFlashlightWrite.AccessDenied
        val result = setFlashlightHandler.execute(buildJsonObject { put("enabled", true) })
        assertEquals(AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED, result.codeOrNull())
    }

    /** 手电筒读回不一致返回状态未确认。 */
    @Test
    fun `手电筒读回不一致`() = runBlocking {
        facts.flashlightStateValue = AgentFlashlightState.Reported(false)
        facts.flashlightWriteValue = AgentFlashlightWrite.Accepted
        val result = setFlashlightHandler.execute(buildJsonObject { put("enabled", true) })
        assertEquals(AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED, result.codeOrNull())
        assertEquals(listOf(true), facts.flashlightWrites)
    }
}
