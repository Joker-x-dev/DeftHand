package com.joker.defthand

import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.impl.runtime.local.LocalLlmEngine
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 设备回归测试使用应用实际注册的工具执行器。 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutomationTestEntryPoint {
    /** @return 端侧推理引擎，测试不得切换用户默认模型 */
    fun localEngine(): LocalLlmEngine

    /** @return 当前模型配置 */
    fun provider(): AiEngineProvider

    /** @return 应用工具执行器 */
    fun executor(): ToolExecutor
}
