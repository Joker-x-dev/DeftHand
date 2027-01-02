package com.joker.defthand

import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 设备回归测试使用应用实际注册的工具执行器。 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutomationTestEntryPoint {
    /** @return 应用工具执行器 */
    fun executor(): ToolExecutor
}
