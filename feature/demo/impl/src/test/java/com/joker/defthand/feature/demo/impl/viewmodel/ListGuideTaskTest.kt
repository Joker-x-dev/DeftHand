package com.joker.defthand.feature.demo.impl.viewmodel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 使用虚拟时钟检查模拟任务，测试期间不挂载任何列表项。 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListGuideTaskTest {
    /** 让页面协程与测试共享虚拟时钟。 */
    @BeforeTest
    fun installDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    /** 恢复主线程调度。 */
    @AfterTest
    fun resetDispatcher() = Dispatchers.resetMain()

    /** 重复启动不能延长任务，完成后必须先重置。 */
    @Test
    fun completesWithoutCollectors() = runTest {
        val vm = ListGuideViewModel()
        vm.perform(ListGuideAction.Start)
        advanceTimeBy(2000)
        vm.perform(ListGuideAction.Start)
        advanceTimeBy(501)
        assertEquals(ListTaskPhase.Completed, vm.taskPhase.value)
        vm.perform(ListGuideAction.Start)
        vm.perform(ListGuideAction.Fail)
        vm.perform(ListGuideAction.Cancel)
        assertEquals(ListTaskPhase.Completed, vm.taskPhase.value)
        vm.perform(ListGuideAction.Reset)
        assertEquals(ListTaskPhase.Idle, vm.taskPhase.value)
    }

    /** 旧任务的超时不能结束重试，取消后不会回写成功。 */
    @Test
    fun retryHasIndependentDeadline() = runTest {
        val vm = ListGuideViewModel()
        vm.perform(ListGuideAction.Start)
        advanceTimeBy(2000)
        vm.perform(ListGuideAction.Fail)
        assertEquals(ListTaskPhase.Failed, vm.taskPhase.value)
        vm.perform(ListGuideAction.Start)
        advanceTimeBy(600)
        assertEquals(ListTaskPhase.Running, vm.taskPhase.value)
        vm.perform(ListGuideAction.Cancel)
        advanceUntilIdle()
        assertEquals(ListTaskPhase.Idle, vm.taskPhase.value)
    }

    /** 整组任务和状态切换可重复触发，不依赖单次任务。 */
    @Test
    fun repeatableActionsRemainIndependent() = runTest {
        val vm = ListGuideViewModel()
        repeat(2) { round ->
            vm.perform(ListGuideAction.Start)
            vm.perform(ListGuideAction.RunGroup)
            vm.perform(ListGuideAction.Toggle)
            vm.perform(ListGuideAction.Toggle)
            advanceTimeBy(850)
            assertEquals(round == 0, vm.switchValue.value)
            assertFalse(vm.switchRunning.value)
            assertEquals(ListTaskPhase.Running, vm.groupPhase.value)
            vm.perform(ListGuideAction.RunGroup)
            advanceTimeBy(51)
            assertEquals(ListTaskPhase.Completed, vm.groupPhase.value)
            assertTrue(vm.taskPhase.value == ListTaskPhase.Running)
            vm.perform(ListGuideAction.Reset)
        }
        advanceUntilIdle()
        assertEquals(ListTaskPhase.Idle, vm.taskPhase.value)
    }
}
