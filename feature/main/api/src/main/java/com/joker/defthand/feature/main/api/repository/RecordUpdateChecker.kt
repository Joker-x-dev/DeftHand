package com.joker.defthand.feature.main.api.repository

import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordPlanContent
import com.joker.defthand.feature.record.api.model.RecordStep
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.market.api.repository.MarketRepository

/**
 * 录制宏更新检查结果。
 *
 * 与订阅更新结果保持同一形态：每条宏只产生一个结果，页面据此汇总可更新、已最新、失败与无来源的数量。
 *
 * @author Joker.X
 */
sealed interface RecordUpdateResult {

    /** 宏名称。 */
    val name: String

    /**
     * 有新版本可用。
     *
     * @param name 宏名称
     * @param macroId 本地宏标识
     * @param planId 市场方案 ID
     * @param fromVersion 本地已同步版本
     * @param toVersion 远程版本
     */
    data class Available(
        override val name: String,
        val macroId: String,
        val planId: Long,
        val fromVersion: Int,
        val toVersion: Int,
    ) : RecordUpdateResult

    /**
     * 已是最新版本。
     *
     * @param name 宏名称
     */
    data class UpToDate(override val name: String) : RecordUpdateResult

    /**
     * 检查失败。
     *
     * @param name 宏名称
     * @param detail 失败原因，仅用于日志排查
     */
    data class Failed(override val name: String, val detail: String?) : RecordUpdateResult

    /**
     * 跳过：宏没有市场来源，属于本地录制。
     *
     * @param name 宏名称
     */
    data class Skipped(override val name: String) : RecordUpdateResult
}

/**
 * 录制宏更新检查汇总。
 *
 * 由逐条检查结果换算，页面直接消费计数，不重复遍历结果列表。
 *
 * @param available 有新版本可用的宏
 * @param upToDate 已是最新版本的宏数量
 * @param failed 检查失败的宏数量
 * @param skipped 没有市场来源的宏数量
 * @author Joker.X
 */
data class RecordUpdateSummary(
    val available: List<RecordUpdateResult.Available> = emptyList(),
    val upToDate: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
) {

    /** 是否存在可检查的市场来源。 */
    val hasSource: Boolean
        get() = available.isNotEmpty() || upToDate > 0 || failed > 0

    /** 是否存在可下载的新版本。 */
    val hasUpdate: Boolean
        get() = available.isNotEmpty()

    companion object {

        /**
         * 由检查结果换算汇总。
         *
         * @param results 逐条检查结果
         * @return 更新汇总
         * @author Joker.X
         */
        fun from(results: List<RecordUpdateResult>): RecordUpdateSummary = RecordUpdateSummary(
            available = results.filterIsInstance<RecordUpdateResult.Available>(),
            upToDate = results.count { it is RecordUpdateResult.UpToDate },
            failed = results.count { it is RecordUpdateResult.Failed },
            skipped = results.count { it is RecordUpdateResult.Skipped },
        )
    }
}

/**
 * 录制宏更新检查器。
 *
 * 按宏记录的来源方案 ID 读取市场方案详情并比较版本号；确认更新时再下载方案正文，
 * 正文只包含名称与步骤，版本号仍以方案详情为准。
 *
 * @param marketRepository 方案市场仓库
 * @author Joker.X
 */
@Singleton
class RecordUpdateChecker @Inject internal constructor(
    private val marketRepository: MarketRepository,
) {

    /**
     * 检查全部宏的更新。
     *
     * 没有市场来源的宏标记为跳过；单条检查失败不影响其余宏，结果按入参顺序返回。
     *
     * @param macros 当前宏列表
     * @return 每条宏的检查结果
     * @author Joker.X
     */
    suspend fun checkAll(macros: List<RecordMacro>): List<RecordUpdateResult> =
        withContext(Dispatchers.IO) {
            macros.map { macro -> checkOne(macro) }
        }

    /**
     * 下载远程方案的步骤。
     *
     * 市场正文只保存名称与步骤，因此不还原远端方案身份，只取步骤用于覆盖本地宏；
     * 正文解析失败或步骤为空时抛出异常，由调用方计入失败。
     *
     * @param planId 市场方案 ID
     * @return 远程操作步骤
     * @throws IllegalArgumentException 远程方案不包含操作步骤时抛出
     * @author Joker.X
     */
    suspend fun downloadSteps(planId: Long): List<RecordStep> = withContext(Dispatchers.IO) {
        val content = marketRepository.recordRaw(planId).first()
        val plan = RecordPlanContent.parse(content)
        require(plan.steps.isNotEmpty()) { "远程方案不包含操作步骤" }
        plan.steps
    }

    /**
     * 检查单个宏。
     *
     * @param macro 宏
     * @return 检查结果
     * @author Joker.X
     */
    private suspend fun checkOne(macro: RecordMacro): RecordUpdateResult {
        val source = macro.source ?: return RecordUpdateResult.Skipped(macro.name)
        val response = runCatching { marketRepository.recordInfo(source.planId).first() }
            .getOrElse { return RecordUpdateResult.Failed(macro.name, it.message) }
        if (!response.isSucceeded) {
            return RecordUpdateResult.Failed(macro.name, response.message)
        }
        val plan = response.data ?: return RecordUpdateResult.Failed(macro.name, null)
        return if (plan.version > source.version) {
            RecordUpdateResult.Available(
                name = macro.name,
                macroId = macro.id,
                planId = source.planId,
                fromVersion = source.version,
                toVersion = plan.version,
            )
        } else {
            RecordUpdateResult.UpToDate(macro.name)
        }
    }
}
