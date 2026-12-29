package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.feature.rule.api.model.TopActivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** 验证独立调试与规则运行时的界面数据隔离。 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityInspectionTest {
    /** 关闭规则、断连、重连均不得回放上一会话的页面。 */
    @Test
    fun switchingSourcesDiscardsStaleActivities() = runTest {
        val running = MutableStateFlow(true)
        val connected = MutableStateFlow(true)
        val runtime = MutableStateFlow(TopActivity("rules"))
        val received = mutableListOf<TopActivity>()
        val observer = ActivityInspection.observe(running, connected, runtime)
            .onEach { received.add(it) }
            .launchIn(backgroundScope)
        runCurrent()
        running.value = false
        runCurrent()
        runtime.value = TopActivity("stale")
        ActivityInspection.publish(TopActivity("inspected"))
        runCurrent()
        connected.value = false
        runCurrent()
        ActivityInspection.publish(TopActivity("disconnected"))
        connected.value = true
        runCurrent()
        assertEquals(listOf("rules", "", "inspected", ""), received.map { it.appId })
        ActivityInspection.publish(TopActivity("fresh"))
        runCurrent()
        assertEquals("fresh", received.last().appId)
        observer.cancel()
        runCurrent()
        ActivityInspection.publish(TopActivity("closed"))
        runCurrent()
        assertEquals("fresh", received.last().appId)
    }
}
