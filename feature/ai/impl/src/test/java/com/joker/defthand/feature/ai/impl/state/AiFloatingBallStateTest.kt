package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.datastore.AiFloatingBallStoreDataSource
import com.joker.defthand.feature.ai.api.model.AiFloatingBallPosition
import com.joker.defthand.feature.ai.api.model.AiFloatingBallSide
import com.joker.defthand.feature.ai.api.repository.AiFloatingBallRepository
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * 悬浮球状态水合与持久化顺序测试。
 *
 * 覆盖初始化读取未完成时的用户更新、持久化写入顺序与位置字段的独立更新保护。
 *
 * @author Joker.X
 */
class AiFloatingBallStateTest {

    /** 初始读取未完成时用户开启悬浮球，晚到的旧值不能覆盖内存状态，且新值最终持久化。 */
    @Test
    fun updateDuringHydrationWinsAndIsPersisted() = runBlocking {
        val store = FakeStore(initialEnabled = false, initialPosition = AiFloatingBallPosition())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val state = AiFloatingBallState(AiFloatingBallRepository(store), scope)
            store.readEnabledStarted.await()
            state.updateEnabled(true)
            store.enabledGate.complete(Unit)
            store.positionGate.complete(Unit)

            withTimeout(3_000) { store.enabledWrites.await() }
            assertTrue(state.enabled.value)
            assertEquals(listOf(true), store.savedEnabled)
        } finally {
            scope.cancel()
        }
    }

    /** 初始化前的连续开关更新按发生顺序持久化。 */
    @Test
    fun multipleEnabledUpdatesKeepOrderAfterHydration() = runBlocking {
        val store = FakeStore(initialEnabled = false, initialPosition = AiFloatingBallPosition())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val state = AiFloatingBallState(AiFloatingBallRepository(store), scope)
            store.readEnabledStarted.await()
            state.updateEnabled(true)
            state.updateEnabled(false)
            state.updateEnabled(true)
            store.enabledGate.complete(Unit)
            store.positionGate.complete(Unit)

            withTimeout(3_000) { store.thirdEnabledWrite.await() }
            assertTrue(state.enabled.value)
            assertEquals(listOf(true, false, true), store.savedEnabled)
        } finally {
            scope.cancel()
        }
    }

    /** 位置读取未完成时用户更新位置，内存与持久化均以用户的新位置为准。 */
    @Test
    fun positionUpdateDuringHydrationWins() = runBlocking {
        val oldPosition = AiFloatingBallPosition(side = AiFloatingBallSide.RIGHT, verticalFraction = 0.2f)
        val newPosition = AiFloatingBallPosition(side = AiFloatingBallSide.LEFT, verticalFraction = 2f)
        val store = FakeStore(initialEnabled = true, initialPosition = oldPosition)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val state = AiFloatingBallState(AiFloatingBallRepository(store), scope)
            // 首次读取先完成开关，再开始位置读取；位置读取保持挂起时模拟用户更新位置。
            store.enabledGate.complete(Unit)
            store.readPositionStarted.await()
            state.updatePosition(newPosition)
            store.positionGate.complete(Unit)

            withTimeout(3_000) { store.positionSaved.await() }
            assertEquals(AiFloatingBallSide.LEFT, state.position.value.side)
            assertEquals(1f, state.position.value.verticalFraction)
            assertEquals(listOf(newPosition.normalized()), store.savedPositions)
            assertTrue(state.enabled.value)
        } finally {
            scope.cancel()
        }
    }

    /** 可控制读取与写入时机的悬浮球数据源替身。 */
    private class FakeStore(
        private val initialEnabled: Boolean,
        private val initialPosition: AiFloatingBallPosition,
    ) : AiFloatingBallStoreDataSource {

        /** 开关读取开始信号。 */
        val readEnabledStarted = CompletableDeferred<Unit>()

        /** 位置读取开始信号。 */
        val readPositionStarted = CompletableDeferred<Unit>()

        /** 开关读取闸门。 */
        val enabledGate = CompletableDeferred<Unit>()

        /** 位置读取闸门。 */
        val positionGate = CompletableDeferred<Unit>()

        /** 首次开关持久化完成信号。 */
        val enabledWrites = CompletableDeferred<Unit>()

        /** 第三次开关持久化完成信号。 */
        val thirdEnabledWrite = CompletableDeferred<Unit>()

        /** 位置持久化完成信号。 */
        val positionSaved = CompletableDeferred<Unit>()

        /** 已持久化开关记录。 */
        val savedEnabled: MutableList<Boolean> = Collections.synchronizedList(mutableListOf())

        /** 已持久化位置记录。 */
        val savedPositions: MutableList<AiFloatingBallPosition> = Collections.synchronizedList(mutableListOf())

        override suspend fun readEnabled(): Boolean {
            readEnabledStarted.complete(Unit)
            enabledGate.await()
            return initialEnabled
        }

        override suspend fun readPosition(): AiFloatingBallPosition {
            readPositionStarted.complete(Unit)
            positionGate.await()
            return initialPosition
        }

        override suspend fun writeEnabled(enabled: Boolean) {
            savedEnabled.add(enabled)
            enabledWrites.complete(Unit)
            if (savedEnabled.size == 3) thirdEnabledWrite.complete(Unit)
        }

        override suspend fun writePosition(position: AiFloatingBallPosition) {
            savedPositions.add(position)
            positionSaved.complete(Unit)
        }
    }
}
