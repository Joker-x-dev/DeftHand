package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.api.repository.SubagentProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 子代理测试用的档案仓库。
 *
 * 以内存状态模拟持久化仓库，内置档案由测试显式传入，覆盖默认档案、增删改与启停，
 * 使执行器与工具处理器测试不依赖键值存储。
 *
 * @param initial 初始档案列表
 * @author Joker.X
 */
internal class FakeSubagentProfileRepository(
    initial: List<SubagentProfile> = SubagentBuiltinProfiles.ALL,
) : SubagentProfileRepository {

    /** 当前档案列表。 */
    private val state = MutableStateFlow(initial)

    /** 对外暴露的档案列表。 */
    override val profiles: StateFlow<List<SubagentProfile>> = state

    override suspend fun addProfile(profile: SubagentProfile): Result<SubagentProfile> {
        state.value = state.value + profile.copy(builtin = false)
        return Result.success(profile)
    }

    override suspend fun updateProfile(profile: SubagentProfile): Result<Unit> {
        if (state.value.none { item -> item.name == profile.name }) {
            return Result.failure(NoSuchElementException("档案不存在"))
        }
        state.value = state.value.map { item -> if (item.name == profile.name) profile else item }
        return Result.success(Unit)
    }

    override suspend fun deleteProfile(name: String): Result<Unit> {
        if (name in SubagentBuiltinProfiles.NAMES) {
            return Result.failure(IllegalArgumentException("内置档案不可删除"))
        }
        state.value = state.value.filterNot { item -> item.name == name }
        return Result.success(Unit)
    }

    override suspend fun setProfileEnabled(name: String, enabled: Boolean): Result<Unit> {
        if (state.value.none { item -> item.name == name }) {
            return Result.failure(NoSuchElementException("档案不存在"))
        }
        state.value = state.value.map { item ->
            if (item.name == name) item.copy(enabled = enabled) else item
        }
        return Result.success(Unit)
    }

    override suspend fun reload(): Result<List<SubagentProfile>> = Result.success(state.value)
}
