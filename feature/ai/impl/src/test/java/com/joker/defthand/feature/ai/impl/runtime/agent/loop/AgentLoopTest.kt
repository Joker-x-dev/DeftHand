package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.CoordinatedRunControl
import com.joker.defthand.feature.ai.impl.coordinator.ChatToolAuthorization
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import kotlin.test.assertFalse
import kotlinx.coroutines.yield
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AgentModelFailure
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequestPurpose
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.agentToolDescriptor
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.completed
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.paused
import com.joker.defthand.feature.ai.impl.runtime.browser.history

/**
 * Agent 主循环行为测试。
 *
 * 覆盖单轮对话、单轮多工具、工具结果回填顺序、取消、暂停恢复、补充指令、上下文压缩成功与失败降级、
 * 轮次上限、工具不可用与工具审批。
 *
 * @author Joker.X
 */
class AgentLoopTest {

    /** 关闭的工具可由主聊天检索，元工具不进入业务执行器。 */
    @Test
    fun discoverInCompactAndFullChat() = runBlocking {
        for (compact in listOf(false, true)) {
            var queries = 0
            var rounds = 0
            val client = ScriptedAgentProviderClient { request, _ ->
                assertTrue(request.tools.toString().contains("discover_capabilities"))
                if (rounds++ == 0) {
                    assistantToolCalls(ToolCall("discover", "discover_capabilities", """{"query":"闹钟"}"""))
                } else assistantText("完成")
            }
            val request = loopRequest(executor = ToolExecutor { error("发现工具不能执行业务操作") }).copy(
                catalogOptions = AgentToolCatalogOptions(compactMode = compact),
                discovery = { query, enable, _ ->
                    assertEquals("闹钟", query)
                    assertEquals("", enable)
                    queries++
                    "set_alarm 已关闭"
                },
            )
            val events = newAgentLoop(client, loopTool("echo")).run(request).toList()
            assertTrue(events.last() is AgentEvent.RunFinished)
            assertEquals(1, queries)
        }
    }

    /** 本地拒绝开启时不请求模型，也不提交工具。 */
    @Test
    fun declinedLocalToolSkipsInference() = runBlocking {
        var requests = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            requests++
            assistantText("意外调用")
        }
        val request = loopRequest().copy(prepareTool = { "已取消" })
        val events = newAgentLoop(client, loopTool("echo")).run(request).toList()
        assertTrue(events.filterIsInstance<AgentEvent.RunFailed>().any { it.code == "tool_enable_cancelled" })
        assertEquals(0, requests)
    }

    /** 偏好读取失败后，即使能力刷新也保持纯对话，正常返回文本。 */
    @Test
    fun textOnlyRunCompletesAfterCapabilityRefresh() = runBlocking {
        var completed: ModelResponse.Text? = null
        val client = ScriptedAgentProviderClient { request, _ ->
            assertTrue(request.tools.isEmpty())
            assistantText("普通问答")
        }
        val base = loopRequest(onCompleted = { completed = it })
        val request = base.copy(
            toolsAllowed = false,
            catalogOptions = base.catalogOptions.copy(compactMode = true),
            capabilitiesProvider = { base.capabilities.copy(rootAvailable = !base.capabilities.rootAvailable) },
        )
        val events = newAgentLoop(client, loopTool("echo")).run(request).toList()
        assertTrue(events.last() is AgentEvent.RunFinished)
        assertEquals("普通问答", completed?.content)
    }

    /** 工具设置不可用时禁止发布精简目录，拒绝模型自行构造的调用。 */
    @Test
    fun textOnlyRunRejectsUnsolicitedToolCalls() = runBlocking {
        var submissions = 0
        val client = ScriptedAgentProviderClient { request, _ ->
            assertTrue(request.tools.isEmpty())
            assistantToolCalls(ToolCall("blocked", "set_alarm", "{}"))
        }
        val request = loopRequest(executor = ToolExecutor {
            submissions++
            ToolResult(okContent("unexpected"))
        }).copy(toolsAllowed = false)
        val events = newAgentLoop(client, loopTool("set_alarm")).run(request).toList()
        assertTrue(events.filterIsInstance<AgentEvent.RunFailed>().any { it.code == "tool_preferences_unavailable" })
        assertEquals(0, submissions)
    }

    /** 模型合并入口只提交所选动作，保留原调用标识。 */
    @Test
    fun groupedActionRoutesToExecutor() = runBlocking {
        val submitted = mutableListOf<ToolCall>()
        var rounds = 0
        val client = ScriptedAgentProviderClient { request, _ ->
            assertTrue(request.tools.toString().contains("device_info"))
            if (rounds++ == 0) {
                assistantToolCalls(ToolCall("read", "device_info", """{"operation":"get_sound_state"}"""))
            } else assistantText("完成")
        }
        val loop = newAgentLoop(client, loopTool("get_sound_state"), loopTool("get_display_state"))
        loop.run(loopRequest(executor = ToolExecutor { call ->
            submitted += call
            ToolResult(okContent("ok"))
        })).toList()
        assertEquals("get_sound_state", submitted.single().name)
        assertEquals("read", submitted.single().id)
        assertEquals("{}", submitted.single().argumentsJson)
    }

    /** 授权取消后同批备用读法不再询问，两个调用均返回结果。 */
    @Test
    fun denialCancelsRemainingBatch() = runBlocking {
        var checks = 0
        var submitted = 0
        var rounds = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            if (rounds++ == 0) assistantToolCalls(
                ToolCall("display", "device_info", """{"operation":"get_display_state"}"""),
                ToolCall("setting", "device_info", """{"operation":"get_setting"}"""),
            ) else assistantText("已取消")
        }
        val loop = newAgentLoop(client, loopTool("get_display_state"), loopTool("get_setting"))
        val request = loopRequest(executor = ToolExecutor {
            submitted++
            ToolResult(okContent("unexpected"))
        }).copy(authorize = { checks++; "授权已取消" })
        val events = loop.run(request).toList()
        assertEquals(1, checks)
        assertEquals(0, submitted)
        assertEquals(2, events.count { it is AgentEvent.ToolFinished })
    }

    /** 亮度数值已取得时，同批和下一轮都不再发起附加授权。 */
    @Test
    fun brightnessReadStopsRedundantChecks() = runBlocking {
        var checks = 0
        var rounds = 0
        val client = ScriptedAgentProviderClient { request, _ ->
            if (rounds++ == 0) assistantToolCalls(
                ToolCall("setting", "get_setting", """{"namespace":"system","key":"screen_brightness"}"""),
                ToolCall("display", "get_display_state", "{}"),
            ) else {
                assertTrue(request.tools.isEmpty())
                assistantText("亮度值为 102")
            }
        }
        val loop = newAgentLoop(client, loopTool("get_setting"), loopTool("get_display_state"))
        val request = loopRequest(prompt = "当前屏幕亮度是多少？", executor = ToolExecutor {
            ToolResult("""{"ok":true,"namespace":"system","key":"screen_brightness","present":true,"value":"102"}""")
        }).copy(authorize = { checks++; null })
        val events = loop.run(request).toList()
        assertEquals(1, checks)
        assertTrue(events.last() is AgentEvent.RunFinished)
    }

    /** 两轮返回相同调用标识时只允许一次时钟提交。 */
    @Test
    fun clockCallIsNotReplayedAcrossRounds() = runBlocking {
        for (name in listOf("set_alarm", "set_timer")) {
            var rounds = 0
            var submitted = 0
            val client = ScriptedAgentProviderClient { _, _ ->
                if (rounds++ < 2) assistantToolCalls(ToolCall("duplicate", name, "{}")) else assistantText("结束")
            }
            val request = loopRequest(executor = ToolExecutor {
                submitted++
                ToolResult(okContent(name))
            })
            newAgentLoop(client, loopTool(name)).run(request).toList()
            assertEquals(1, submitted)
        }
    }

    /** 完整主循环中，授权回调不能充当操作确认，确认时撤权不得执行。 */
    @Test
    fun interactiveAuthorizationSeparatesApprovalAndRechecksAccess() = runBlocking {
        for (revoke in listOf(false, true)) {
            val registry = DefaultAgentToolRequirementRegistry()
            val control = CoordinatedRunControl()
            val name = "get_display_state"
            var device = AgentToolCapabilities(rootAvailable = false)
            val authorization = ChatToolAuthorization(registry, AgentCapabilitySource { device })
            var rounds = 0
            var executed = 0
            val client = ScriptedAgentProviderClient { _, _ ->
                if (rounds++ == 0) assistantToolCalls(ToolCall("operation", name, "{}")) else assistantText("完成")
            }
            val request = loopRequest(
                control = control,
                executor = ToolExecutor {
                    executed++
                    ToolResult(okContent(name))
                },
                approvalPolicy = AgentToolApprovalPolicy { registry.find(name) },
            ).copy(
                catalogOptions = AgentToolCatalogOptions(interactiveAuthorization = true),
                authorize = { call -> authorization.check(call, control) { true } },
                executionReady = { device.shellAvailable },
            )
            withTimeout(5_000L) {
                val run = async { newAgentLoop(client, loopTool(name)).run(request).toList() }
                val card = requireNotNull(authorization.pending.first { it != null })
                assertEquals(0, executed)
                device = device.copy(shellAvailable = true)
                assertTrue(control.resolveApprovalOf(card.toolCallId, AgentApprovalDecision.Approve))
                assertFalse(control.resolveApprovalOf(card.toolCallId, AgentApprovalDecision.Approve))
                // 原调用单独注册审批，首张卡片的迟到回调无法通过该审批。
                while (authorization.pending.value != null || !control.isAwaitingApproval) yield()
                assertEquals(0, executed)
                if (revoke) device = device.copy(shellAvailable = false)
                assertTrue(control.resolveApprovalOf("operation", AgentApprovalDecision.Approve))
                val events = run.await()
                assertEquals(1, events.count { it is AgentEvent.ToolApprovalRequired })
                assertEquals(if (revoke) 0 else 1, executed)
            }
        }
    }

    @Test
    fun singleRoundWithoutToolsFinishes() = runBlocking {
        val client = ScriptedAgentProviderClient { _, _ -> assistantText("已经打开设置") }
        val loop = newAgentLoop(client, loopTool("echo"))
        var completed: ModelResponse.Text? = null
        val events = loop.run(loopRequest(onCompleted = { completed = it })).toList()

        assertEquals(AgentEvent.RunStarted(0, 0, 1, false), events.first())
        assertTrue(events.any { it is AgentEvent.AssistantReceived })
        assertTrue(events.any { it is AgentEvent.RoundFinished })
        assertTrue(events.last() is AgentEvent.RunFinished)
        assertEquals("已经打开设置", completed?.content)
        assertEquals(
            listOf(AgentMessageRoles.USER, AgentMessageRoles.ASSISTANT),
            completed?.transcript?.map { message -> message.role },
        )
    }

    @Test
    fun multiToolRoundBackfillsEveryResultBeforeNextRound() = runBlocking {
        var calls = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            calls += 1
            if (calls == 1) {
                assistantToolCalls(
                    ToolCall("call-a", "echo_a", "{\"value\":1}"),
                    ToolCall("call-b", "echo_b", "{}"),
                )
            } else {
                assistantText("两个工具都执行完成")
            }
        }
        val executed = mutableListOf<String>()
        val executor = ToolExecutor { call ->
            executed += call.name
            ToolResult(okContent(call.name))
        }
        val loop = newAgentLoop(client, loopTool("echo_a"), loopTool("echo_b"))
        var completed: ModelResponse.Text? = null
        val events = loop.run(
            loopRequest(executor = executor, onCompleted = { completed = it }),
        ).toList()

        assertEquals(listOf("echo_a", "echo_b"), executed)
        val transcript = completed?.transcript.orEmpty()
        assertEquals(
            listOf(
                AgentMessageRoles.USER,
                AgentMessageRoles.ASSISTANT,
                AgentMessageRoles.TOOL,
                AgentMessageRoles.TOOL,
                AgentMessageRoles.ASSISTANT,
            ),
            transcript.map { message -> message.role },
        )
        assertEquals(listOf("call-a", "call-b"), transcript.filter { it.role == AgentMessageRoles.TOOL }
            .map { message -> message.toolCallId })
        // 第一轮工具结果全部回填后才发起第二轮请求
        assertEquals(listOf("call-a", "call-b"), client.requests[1].toolResultIds())
        val firstRoundFinished = events.indexOfFirst { event ->
            event is AgentEvent.RoundFinished && event.round == 1
        }
        val secondRoundStarted = events.indexOfFirst { event ->
            event is AgentEvent.RoundStarted && event.round == 2
        }
        assertTrue(firstRoundFinished in 0 until secondRoundStarted, "第二轮必须晚于第一轮结束")
    }

    @Test
    fun parallelToolCallsKeepDeclarationOrder() = runBlocking {
        var calls = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            calls += 1
            if (calls == 1) {
                assistantToolCalls(
                    ToolCall("call-a", "echo_a", "{}"),
                    ToolCall("call-b", "echo_b", "{}"),
                )
            } else {
                assistantText("完成")
            }
        }
        val executed: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val executor = ToolExecutor { call ->
            // 先声明的调用更慢完成，验证回填顺序与完成顺序无关
            if (call.name == "echo_a") Thread.sleep(80L)
            executed += call.name
            ToolResult(okContent(call.name))
        }
        val loop = newAgentLoop(client, loopTool("echo_a"), loopTool("echo_b"))
        var completed: ModelResponse.Text? = null
        loop.run(
            loopRequest(
                executor = executor,
                parallelToolCalls = true,
                onCompleted = { completed = it },
            ),
        ).toList()

        assertEquals(listOf("call-a", "call-b"), client.requests[1].toolResultIds())
        assertEquals(
            listOf("call-a", "call-b"),
            completed?.transcript?.filter { message -> message.role == AgentMessageRoles.TOOL }
                ?.map { message -> message.toolCallId },
        )
        assertEquals(setOf("echo_a", "echo_b"), executed.toSet())
    }

    @Test
    fun cancelEmitsCancelledWithoutFinish() = runBlocking {
        val control = TestRunControl()
        val client = ScriptedAgentProviderClient { _, _ ->
            assistantToolCalls(ToolCall("call-a", "echo", "{}"))
        }
        val executor = ToolExecutor {
            control.cancel()
            ToolResult(okContent("echo"))
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        val events = loop.run(loopRequest(control = control, executor = executor)).toList()

        assertTrue(events.any { it is AgentEvent.Cancelled })
        assertTrue(events.none { it is AgentEvent.RunFinished })
        assertEquals(1, client.requests.size)
    }

    @Test
    fun pauseBlocksNextRoundUntilResume() = runBlocking {
        val control = TestRunControl(paused = true)
        val client = ScriptedAgentProviderClient { _, _ -> assistantText("完成") }
        val loop = newAgentLoop(client)
        val events = mutableListOf<AgentEvent>()
        val job = launch {
            loop.run(loopRequest(control = control)).collect { event -> events += event }
        }
        delay(150L)
        assertTrue(
            events.none { event -> event is AgentEvent.RoundStarted },
            "暂停期间不应发起模型请求",
        )
        control.resume()
        withTimeout(5_000L) { job.join() }
        assertTrue(events.any { event -> event is AgentEvent.RunFinished })
    }

    @Test
    fun steeringIsInjectedAtNextRoundBoundary() = runBlocking {
        var polls = 0
        val steering = AgentSteeringSource {
            polls += 1
            if (polls == 2) "顺便报告电量" else null
        }
        var calls = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            calls += 1
            assistantText(if (calls == 1) "第一次回答" else "第二次回答")
        }
        val loop = newAgentLoop(client)
        var completed: ModelResponse.Text? = null
        loop.run(
            loopRequest(steering = steering, onCompleted = { completed = it }),
        ).toList()

        assertEquals(2, client.requests.size)
        assertTrue(client.requests[1].allText().contains("用户补充指令：顺便报告电量"))
        assertEquals("第二次回答", completed?.content)
        // 补充指令计入用户轮次，因此 transcript 中出现第三条用户消息
        assertEquals(2, completed?.transcript?.count { message -> message.role == AgentMessageRoles.USER })
    }

    @Test
    fun capabilityChangeRebuildsSystemPromptAtRoundBoundary() = runBlocking {
        var chatCalls = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            chatCalls += 1
            if (chatCalls == 1) {
                assistantToolCalls(ToolCall("call-a", "echo", "{}"))
            } else {
                assistantText("完成")
            }
        }
        var refreshes = 0
        val loop = newAgentLoop(client, loopTool("echo"))
        val request = loopRequest(
            executor = ToolExecutor { ToolResult(okContent("echo")) },
        ).copy(
            capabilitiesProvider = {
                refreshes += 1
                loopCapabilities(rootAvailable = refreshes > 1)
            },
        )
        loop.run(request).toList()

        assertTrue(client.requests[0].allText().contains("root=no"))
        assertTrue(client.requests[1].allText().contains("root=yes"))
    }

    @Test
    fun compactionRunsAfterRoundAndEmitsEvents() = runBlocking {
        var chatCalls = 0
        val client = ScriptedAgentProviderClient { request, onEvent ->
            if (request.purpose == ProviderRequestPurpose.COMPACTION) {
                summaryResponse("压缩摘要")
            } else {
                onEvent(ProviderEvent.Usage(AgentTokenUsage(contextTokens = 900, inputTokens = 900), 900))
                chatCalls += 1
                if (chatCalls == 1) {
                    assistantToolCalls(ToolCall("call-a", "echo", "{}"))
                } else {
                    assistantText("完成")
                }
            }
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        val events = loop.run(
            loopRequest(
                history = longHistory(),
                config = loopConfig(contextWindow = 1_000, autoCompactionEnabled = true),
            ),
        ).toList()

        assertTrue(
            events.any { event ->
                event is AgentEvent.ContextCompaction && event.phase == AgentEvent.ContextCompaction.PHASE_STARTED
            },
            "达到窗口阈值时应触发压缩",
        )
        assertTrue(
            events.any { event ->
                event is AgentEvent.ContextCompaction && event.phase == AgentEvent.ContextCompaction.PHASE_COMPLETED
            },
            "压缩成功后应下发完成事件",
        )
        assertTrue(events.any { event -> event is AgentEvent.RunFinished })
    }

    @Test
    fun compactionEmbedsSubagentsDigestFromRequestProvider() = runBlocking {
        var chatCalls = 0
        val digest = "<subagents>- build-fix (full, completed, tools=3): 修复构建</subagents>"
        val client = ScriptedAgentProviderClient { request, onEvent ->
            if (request.purpose == ProviderRequestPurpose.COMPACTION) {
                summaryResponse("压缩摘要")
            } else {
                onEvent(ProviderEvent.Usage(AgentTokenUsage(contextTokens = 900, inputTokens = 900), 900))
                chatCalls += 1
                if (chatCalls == 1) {
                    assistantToolCalls(ToolCall("call-a", "echo", "{}"))
                } else {
                    assistantText("完成")
                }
            }
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        var digestReads = 0
        val request = loopRequest(
            history = longHistory(),
            config = loopConfig(contextWindow = 1_000, autoCompactionEnabled = true),
        ).copy(
            subagentsDigestProvider = {
                digestReads += 1
                digest
            },
        )
        loop.run(request).toList()

        assertTrue(digestReads >= 1, "达到压缩条件后应读取索引")
        val followUp = client.requests.last { it.purpose != ProviderRequestPurpose.COMPACTION }
        assertTrue(followUp.allText().contains(digest), "压缩后的下一轮请求应保留可续接索引")
    }

    @Test
    fun digestProviderIsNotReadWithoutCompaction() = runBlocking {
        val loop = newAgentLoop(ScriptedAgentProviderClient { _, _ -> assistantText("完成") })
        var digestReads = 0
        val request = loopRequest(config = loopConfig())
            .copy(subagentsDigestProvider = { digestReads += 1; "<subagents/>" })
        loop.run(request).toList()

        assertEquals(0, digestReads)
    }

    @Test
    fun compactionFailureKeepsConversationRunning() = runBlocking {
        var chatCalls = 0
        val client = ScriptedAgentProviderClient { request, onEvent ->
            if (request.purpose == ProviderRequestPurpose.COMPACTION) {
                throw AgentModelFailure("CONTEXT_SUMMARY_FAILED", false, "摘要请求失败")
            }
            onEvent(ProviderEvent.Usage(AgentTokenUsage(contextTokens = 900, inputTokens = 900), 900))
            chatCalls += 1
            if (chatCalls == 1) {
                assistantToolCalls(ToolCall("call-a", "echo", "{}"))
            } else {
                assistantText("完成")
            }
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        val events = loop.run(
            loopRequest(
                history = longHistory(),
                config = loopConfig(contextWindow = 1_000, autoCompactionEnabled = true),
            ),
        ).toList()

        assertTrue(
            events.any { event ->
                event is AgentEvent.ContextCompaction && event.phase == AgentEvent.ContextCompaction.PHASE_FAILED
            },
            "压缩失败应下发失败事件",
        )
        assertTrue(events.any { event -> event is AgentEvent.RunFinished })
    }

    @Test
    fun roundLimitTerminatesRun() = runBlocking {
        val client = ScriptedAgentProviderClient { _, _ ->
            assistantToolCalls(ToolCall("call-a", "echo", "{}"))
        }
        var executed = 0
        val executor = ToolExecutor {
            executed += 1
            ToolResult(okContent("echo"))
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        val events = loop.run(
            loopRequest(executor = executor, maxRounds = 1),
        ).toList()

        assertEquals(1, executed)
        assertTrue(
            events.any { event ->
                event is AgentEvent.RunFailed && event.code == "ROUND_LIMIT_EXCEEDED"
            },
            "超过轮次上限应以失败终止",
        )
        assertTrue(events.none { it is AgentEvent.RunFinished })
    }

    @Test
    fun unavailableToolIsRejectedWithoutExecution() = runBlocking {
        var calls = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            calls += 1
            if (calls == 1) {
                assistantToolCalls(ToolCall("call-a", "missing", "{}"))
            } else {
                assistantText("完成")
            }
        }
        var executed = 0
        val executor = ToolExecutor {
            executed += 1
            ToolResult(okContent("missing"))
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        var completed: ModelResponse.Text? = null
        loop.run(loopRequest(executor = executor, onCompleted = { completed = it })).toList()

        assertEquals(0, executed)
        val toolMessages = completed?.transcript.orEmpty().filter { message ->
            message.role == AgentMessageRoles.TOOL
        }
        assertEquals(1, toolMessages.size)
        assertTrue(toolMessages.single().content.contains("TOOL_NOT_AVAILABLE"))
    }

    @Test
    fun rejectedApprovalSkipsToolExecution() = runBlocking {
        val control = TestRunControl(approvalDecision = AgentApprovalDecision.Reject("不批准"))
        var calls = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            calls += 1
            if (calls == 1) {
                assistantToolCalls(ToolCall("call-a", "echo", "{}"))
            } else {
                assistantText("完成")
            }
        }
        var executed = 0
        val executor = ToolExecutor {
            executed += 1
            ToolResult(okContent("echo"))
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        var completed: ModelResponse.Text? = null
        val events = loop.run(
            loopRequest(
                control = control,
                executor = executor,
                approvalPolicy = AgentToolApprovalPolicy {
                    LocalToolRequirement(rootRequirement = RootRequirement.REQUIRED)
                },
                onCompleted = { completed = it },
            ),
        ).toList()

        assertEquals(1, control.approvalRequests.size)
        assertEquals(0, executed)
        assertTrue(events.any { it is AgentEvent.ToolApprovalRequired })
        val toolMessage = completed?.transcript.orEmpty().first { message ->
            message.role == AgentMessageRoles.TOOL
        }
        assertTrue(toolMessage.content.contains("TOOL_REJECTED"))
    }

    @Test
    fun approvedToolExecutesAfterApproval() = runBlocking {
        val control = TestRunControl(approvalDecision = AgentApprovalDecision.AlwaysApprove)
        var calls = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            calls += 1
            when (calls) {
                1, 2 -> assistantToolCalls(ToolCall("call-" + calls, "echo", "{}"))
                else -> assistantText("完成")
            }
        }
        var executed = 0
        val executor = ToolExecutor {
            executed += 1
            ToolResult(okContent("echo"))
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        loop.run(
            loopRequest(
                control = control,
                executor = executor,
                approvalPolicy = AgentToolApprovalPolicy {
                    LocalToolRequirement(rootRequirement = RootRequirement.REQUIRED)
                },
            ),
        ).toList()

        // 同一工具第二次调用沿用「始终允许」，不再请求审批
        assertEquals(1, control.approvalRequests.size)
        assertEquals(2, executed)
    }

    /** 端侧模型返回畸形数组字符串时，前端按 Schema 统一归一化后再交给执行器。 */
    @Test
    fun malformedToolArgumentsAreNormalizedBySchema() = runBlocking {
        var calls = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            calls += 1
            if (calls == 1) {
                assistantToolCalls(
                    ToolCall("call-a", "echo", "{\"names\":\"[<|\\\"|>memory_get<|\\\"|>]\",\"index\":\"7\"}"),
                )
            } else {
                assistantText("完成")
            }
        }
        val received = mutableListOf<String>()
        val executor = ToolExecutor { call ->
            received += call.argumentsJson
            ToolResult(okContent(call.name))
        }
        val tool = agentToolDescriptor(
            name = "echo",
            description = "测试工具",
            properties = mapOf(
                "names" to kotlinx.serialization.json.Json.parseToJsonElement(
                    "{\"type\":\"array\",\"items\":{\"type\":\"string\"}}",
                ).let { it as kotlinx.serialization.json.JsonObject },
                "index" to com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema.integer("序号"),
            ),
        )
        val loop = newAgentLoop(client, tool)
        loop.run(loopRequest(executor = executor)).toList()

        val arguments = kotlinx.serialization.json.Json.parseToJsonElement(received.single())
            as kotlinx.serialization.json.JsonObject
        val names = arguments["names"] as kotlinx.serialization.json.JsonArray
        assertEquals("memory_get", names.single().jsonPrimitive.content)
        assertEquals(7, arguments["index"]!!.jsonPrimitive.intOrNull)
        // 历史中的助手消息同步保存归一化后的参数
        val assistantHistory = client.requests[1].messages
            .filterIsInstance<kotlinx.serialization.json.JsonObject>()
            .first { message -> message["role"]?.jsonPrimitive?.content == AgentMessageRoles.ASSISTANT }
        val savedCalls = assistantHistory["tool_calls"] as kotlinx.serialization.json.JsonArray
        val savedArguments = savedCalls.single().jsonObject["function"]!!.jsonObject["arguments"]!!.jsonPrimitive.content
        assertTrue(savedArguments.contains("[\"memory_get\"]"), savedArguments)
    }

    /**
     * 构造足以触发压缩的历史消息。
     *
     * @return 历史消息列表
     * @author Joker.X
     */
    private fun longHistory(): List<ConversationMessage> = listOf(
        ConversationMessage(role = AgentMessageRoles.USER, content = "较早请求".repeat(200)),
        ConversationMessage(role = AgentMessageRoles.ASSISTANT, content = "较早回答".repeat(200)),
        ConversationMessage(role = AgentMessageRoles.USER, content = "第二轮请求"),
        ConversationMessage(role = AgentMessageRoles.ASSISTANT, content = "第二轮回答"),
    )

    /**
     * 构造成功结果文本。
     *
     * @param name 工具名
     * @return JSON 结果文本
     * @author Joker.X
     */
    private fun okContent(name: String): String = buildJsonObject {
        put("ok", true)
        put("tool", name)
    }.toString()
}
