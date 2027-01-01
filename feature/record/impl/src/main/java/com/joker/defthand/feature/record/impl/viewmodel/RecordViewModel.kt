package com.joker.defthand.feature.record.impl.viewmodel

import com.joker.defthand.feature.record.impl.service.playbackPermissionError
import com.joker.defthand.feature.record.impl.service.playbackPermissions
import com.joker.defthand.feature.record.impl.service.RecordOverlayWindowService
import com.joker.defthand.feature.record.impl.service.RecordOverlayController
import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.main.api.repository.RecordUpdateChecker
import com.joker.defthand.feature.main.api.repository.RecordUpdateResult
import com.joker.defthand.feature.main.api.repository.RecordUpdateSummary
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.core.model.request.MarketUpdateRequest
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.core.permission.PermissionGate
import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.main.api.model.RecordMacroRow
import com.joker.defthand.feature.market.api.component.MarketShareSheet
import com.joker.defthand.feature.market.api.repository.MarketFileExporter
import com.joker.defthand.feature.market.api.util.MarketPublishSource
import com.joker.defthand.feature.market.api.util.MarketShareContent
import com.joker.defthand.feature.market.api.state.MarketShareState
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.user.api.state.UserState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.record.api.R as RecordRes

/** 分享弹层收起后再展示确认对话框的延迟，避免两个窗口切换互相打断。 */
private const val SHARE_SHEET_DISMISS_DELAY_MS = 250L

/**
 * 自动化页录制标签 ViewModel。
 *
 * 页面做宏服务启停、分类筛选与分类管理（新建、重命名、删除）、宏改名、启用、删除与分享；
 * 回放设置与按键外观在悬浮窗面板内修改。
 * 宏数据直接来自进程级 [RecordMacroState]，保证与应用内页面和悬浮窗共享同一份数据；
 * 宏的步数、时长与分类名在这里换算成可渲染条目，页面不再遍历步骤集合。
 *
 * 列表数据经 [BaseDbListViewModel] 的数据库列表基类装载：宏数据以状态流形式推送，
 * 首次装载走「加载中 → 成功/空」流程，页面因此与其它数据库列表页共用同一套缺省状态。
 * 分类筛选、服务开关与更新标记等业务数据各自独立暴露。
 *
 * @param fileExporter 方案文件导出器
 * @param updateChecker 录制宏更新检查器
 */
@HiltViewModel
class RecordViewModel @Inject constructor(
    private val fileExporter: MarketFileExporter,
    private val updateChecker: RecordUpdateChecker,
    private val marketRepository: MarketRepository,
    private val userState: UserState,
) : BaseDbListViewModel<RecordMacroRow>() {

    /** 管理窗口的实际运行状态，连接中断时允许从启动按钮重新授权。 */
    val serviceEnabled: StateFlow<Boolean> = RecordOverlayWindowService.isRunning

    /** 用户自建分类列表（不含内置「全部」）。 */
    val categories: StateFlow<List<RecordCategory>> = RecordMacroState.categoriesFlow

    /** 全部宏实体，供本 ViewModel 内换算成 [RecordMacroRow]。 */
    private val macros: StateFlow<List<RecordMacro>> = RecordMacroState.macrosFlow

    /** 当前分类筛选状态，取自进程级状态，顶栏分类行与本列表共用。 */
    val categoryFilter: StateFlow<String> = RecordMacroState.selectedCategoryIdFlow

    /** 更新检查与远程下载互斥标记，避免重复发起请求。 */
    private val updateBusy = AtomicBoolean(false)

    /**
     * 进入页面时自动检查出的可更新宏标识。
     *
     * 卡片据此只在确有新版本时展示更新入口，避免每张卡片都出现一个点了才知道结果的按钮。
     */
    private val _updatableMacroIds = MutableStateFlow<Set<String>>(emptySet())

    /** 可更新宏标识集合。 */
    val updatableMacroIds: StateFlow<Set<String>> = _updatableMacroIds.asStateFlow()

    /**
     * 进入录制列表时静默检查一次宏更新。
     *
     * 宏数据异步水合，等待首次非空后再检查；失败保持「无更新」状态。
     *
     * @author Joker.X
     */
    private fun checkMacroUpdatesOnEnter() {
        viewModelScope.launch {
            val snapshot = macros.filter { it.isNotEmpty() }.first()
            val results = runCatching { updateChecker.checkAll(snapshot) }.getOrDefault(emptyList())
            _updatableMacroIds.value = results
                .filterIsInstance<RecordUpdateResult.Available>()
                .map { it.macroId }
                .toSet()
        }
    }

    /**
     * 移除已应用的宏更新标记。
     *
     * @param ids 已写入新步骤的宏标识
     * @author Joker.X
     */
    private fun clearAppliedMacroUpdates(ids: Collection<String>) {
        if (ids.isEmpty()) return
        _updatableMacroIds.value = _updatableMacroIds.value - ids.toSet()
    }

    init {
        initLoad()
        checkMacroUpdatesOnEnter()
    }

    /**
     * 提供按当前分类筛选后的宏条目。
     *
     * @return 可渲染宏条目流
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<RecordMacroRow>> = combine(
        macros, categories, categoryFilter,
    ) { macroList: List<RecordMacro>, categoryList: List<RecordCategory>, filter: String ->
        if (filter == RecordMacroState.ALL_CATEGORY_ID) {
            macroList.map { it.toRow(categoryList) }
        } else {
            macroList.filter { it.categoryId == filter }.map { it.toRow(categoryList) }
        }
    }





    /**
     * 宏服务启停按钮点击。
     *
     * 服务运行中直接关闭；未运行则先校验录制所需能力（高级权限 + 悬浮窗），
     * 就绪时直接开启，缺失时弹出统一权限弹层引导补齐后再开启。
     */
    fun onServiceFabClick() {
        if (serviceEnabled.value) {
            RecordMacroState.setServiceEnabled(false)
            return
        }
        PermissionGate.ensure(PermissionMode.RECORD) { granted ->
            if (granted) {
                RecordMacroState.setServiceEnabled(true)
                // 断连后保留的开关值可能未变化，主动同步被系统拦截的窗口。
                RecordOverlayController.syncNow()
            }
        }
    }

    /**
     * 重命名宏。
     *
     * @param macroId 宏标识
     * @param name 新名称
     */
    fun renameMacro(macroId: String, name: String) {
        RecordMacroState.renameMacro(macroId, name)
    }

    /**
     * 启用或停用宏。
     *
     * @param macroId 宏标识
     * @param enabled 是否启用
     */
    fun setMacroEnabled(macroId: String, enabled: Boolean) {
        if (!enabled) {
            RecordMacroState.setMacroEnabled(macroId, false)
            return
        }
        val macro = macros.value.firstOrNull { it.id == macroId } ?: return
        PermissionGate.ensure(macro.playbackPermissions()) { granted ->
            if (!granted) return@ensure
            // 授权期间宏可能被编辑或删除，节点服务也可能断开。
            val current = macros.value.firstOrNull { it.id == macroId } ?: return@ensure
            val missing = current.playbackPermissionError()
            if (missing == null) RecordMacroState.setMacroEnabled(macroId, true)
            else AppSnackbar.show(missing)
        }
    }

    /**
     * 删除宏。
     *
     * @param macroId 宏标识
     */
    fun deleteMacro(macroId: String) {
        RecordMacroState.deleteMacro(macroId)
    }

    /**
     * 检查并应用宏更新。
     *
     * 被点击的宏没有市场来源时提示本地录制；否则批量检查全部宏，弹窗汇总可更新、
     * 已最新、失败与无来源的数量，确认后逐个下载远程步骤并覆盖本地步骤。
     *
     * @param macroId 被点击的宏标识
     */
    fun onUpdateMacro(macroId: String) {
        val macrosSnapshot = macros.value
        val clicked = macrosSnapshot.firstOrNull { it.id == macroId }
        if (clicked?.source == null) {
            AppSnackbar.show(RecordRes.string.record_update_no_source)
            return
        }
        if (!updateBusy.compareAndSet(false, true)) return
        AppSnackbar.show(RecordRes.string.record_update_checking)
        viewModelScope.launch {
            try {
                val results = updateChecker.checkAll(macrosSnapshot)
                showUpdateSummary(RecordUpdateSummary.from(results))
            } catch (e: Exception) {
                AppSnackbar.show(e.message ?: AppSnackbar.resolveString(RecordRes.string.record_update_failed))
            } finally {
                updateBusy.set(false)
            }
        }
    }

    /**
     * 展示更新检查结果。
     *
     * 没有可检查的市场来源时退回统一提示；存在新版本时提供确认更新入口，
     * 全部已最新或检查失败时只展示汇总。
     *
     * @param summary 更新汇总
     */
    private fun showUpdateSummary(summary: RecordUpdateSummary) {
        if (!summary.hasSource) {
            AppSnackbar.show(RecordRes.string.record_update_no_source)
            return
        }
        val title = AppDialogState.resolveString(RecordRes.string.record_update_title)
        val text = buildString {
            append(
                AppDialogState.resolveString(
                    RecordRes.string.record_update_summary,
                    summary.available.size,
                    summary.upToDate,
                    summary.failed,
                    summary.skipped,
                ),
            )
            summary.available.forEach { item ->
                append('\n')
                append(
                    AppDialogState.resolveString(
                        RecordRes.string.record_update_item,
                        item.name,
                        item.fromVersion,
                        item.toVersion,
                    ),
                )
            }
        }
        if (summary.hasUpdate) {
            AppDialogState.confirm(
                title = title,
                summary = text,
                confirmText = AppDialogState.resolveString(RecordRes.string.record_update_action),
                cancelText = AppDialogState.resolveString(RecordRes.string.record_action_cancel),
                onConfirm = { applyUpdates(summary.available) },
            )
        } else {
            AppDialogState.show(
                title = title,
                summary = text,
                actions = listOf(
                    AppDialogAction(
                        text = AppDialogState.resolveString(RecordRes.string.record_update_close),
                        onClick = { AppDialogState.hide() },
                        isPrimary = true,
                    ),
                ),
            )
        }
    }

    /**
     * 逐个应用远程步骤。
     *
     * 单个方案下载或写入失败只计入失败数量，不影响其余宏；全部处理完成后统一提示结果。
     *
     * @param items 可更新的宏
     */
    private fun applyUpdates(items: List<RecordUpdateResult.Available>) {
        if (!updateBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            var succeeded = 0
            var failed = 0
            val appliedIds = mutableListOf<String>()
            items.forEach { item ->
                val steps = runCatching { updateChecker.downloadSteps(item.planId) }.getOrNull()
                val applied = steps != null &&
                    RecordMacroState.applyMarketUpdate(item.macroId, steps, item.toVersion)
                if (applied) {
                    succeeded++
                    appliedIds += item.macroId
                } else {
                    failed++
                }
            }
            clearAppliedMacroUpdates(appliedIds)
            updateBusy.set(false)
            AppSnackbar.show(
                AppSnackbar.resolveString(RecordRes.string.record_update_done, succeeded, failed),
            )
        }
    }

    /**
     * 分享宏。
     *
     * 弹层提供分享到市场与导出文件两个动作：分享到市场把步骤正文交给市场发布页面，
     * 导出把正文写入系统下载目录。
     *
     * @param macroId 宏标识
     */
    fun onShareMacro(macroId: String) {
        val macro = macros.value.firstOrNull { it.id == macroId }
        if (macro == null) {
            AppSnackbar.show(CoreRes.string.market_share_source_missing)
            return
        }
        viewModelScope.launch {
            // 市场来源标识决定分享时是发布新方案还是更新已发布方案。
            val planId = MarketPublishSource.recordPlanId(macro)
            val authorUserId = resolveMacroAuthorUserId(planId)
            // 已发布且作者不是本人时禁用分享入口，避免重复发布他人的方案。
            val shareEnabled = planId == null ||
                authorUserId == null ||
                authorUserId == userState.userId.value
            MarketShareSheet.show(
                mode = MarketMode.RECORD,
                shareEnabled = shareEnabled,
                shareDisabledSummary = if (shareEnabled) {
                    null
                } else {
                    AppSnackbar.resolveString(CoreRes.string.market_share_not_author)
                },
                onShareToMarket = {
                    val content = MarketShareContent.recordContent(macro)
                    if (planId != null) {
                        viewModelScope.launch {
                            // 弹层收起动画与确认对话框共用窗口切换，延迟到弹层收起后再展示，避免对话框被一并关闭。
                            delay(SHARE_SHEET_DISMISS_DELAY_MS)
                            AppDialogState.confirm(
                            title = AppDialogState.resolveString(
                                CoreRes.string.market_update_confirm_title,
                            ),
                            summary = AppDialogState.resolveString(
                                CoreRes.string.market_update_confirm_text,
                                macro.name,
                            ),
                            confirmText = AppDialogState.resolveString(
                                CoreRes.string.market_update_confirm_action,
                            ),
                            cancelText = AppDialogState.resolveString(
                                CoreRes.string.rule_editor_cancel,
                            ),
                            onConfirm = {
                                viewModelScope.launch {
                                    submitMacroUpdate(planId, content, macro.name)
                                }
                                },
                            )
                        }
                    } else {
                        MarketShareState.prepare(
                            MarketShareState.Draft(
                                mode = MarketMode.RECORD,
                                name = macro.name,
                                content = content,
                                summary = AppSnackbar.resolveString(
                                    RecordRes.string.market_summary_record,
                                    macro.steps.size,
                                    ((MarketShareContent.recordDurationMillis(macro) + 999L) / 1_000L).toInt(),
                                ),
                                // 发布成功后按该标识回写市场来源，后续据此检查更新。
                                macroId = macro.id,
                            ),
                        )
                        MarketNavigator.toPublish(MarketMode.RECORD)
                    }
                },
                onExport = { exportMacro(macro) },
            )
        }
    }

    /**
     * 查询市场方案的作者用户 ID。
     *
     * 查询失败时返回空，调用方按「无法判定作者」处理，不阻断分享入口。
     *
     * @param planId 市场方案 ID
     * @return 作者用户 ID，无法判定时为空
     * @author Joker.X
     */
    private suspend fun resolveMacroAuthorUserId(planId: Long?): Long? {
        if (planId == null) return null
        val response = runCatching { marketRepository.recordInfo(planId).first() }.getOrNull()
        val plan = response?.takeIf { it.isSucceeded }?.data ?: return null
        return plan.authorUserId.takeIf { it > 0 }
    }

    /**
     * 提交录制方案更新。
     *
     * 版本号与审核状态由服务端维护，本地只提交当前步骤正文。
     *
     * @param planId 市场方案 ID
     * @param content 方案正文
     * @param name 方案名称，仅用于结果提示
     * @author Joker.X
     */
    private suspend fun submitMacroUpdate(planId: Long, content: String, name: String) {
        val response = runCatching {
            marketRepository.updateRecord(MarketUpdateRequest(id = planId, content = content)).first()
        }.getOrNull()
        if (response?.isSucceeded == true) {
            AppSnackbar.show(AppSnackbar.resolveString(CoreRes.string.market_update_submitted, name))
        } else {
            val message = response?.message?.takeIf { it.isNotBlank() }
            if (message.isNullOrBlank()) {
                AppSnackbar.show(CoreRes.string.market_update_failed)
            } else {
                AppSnackbar.show(message)
            }
        }
    }

    /**
     * 导出宏正文到系统下载目录。
     *
     * @param macro 录制宏
     */
    private fun exportMacro(macro: RecordMacro) {
        viewModelScope.launch {
            val exported = fileExporter.export(
                fileName = "${macro.name}.json",
                content = MarketShareContent.recordContent(macro),
            )
            AppSnackbar.show(
                if (exported) CoreRes.string.market_export_success else CoreRes.string.market_export_failed,
            )
        }
    }
}

/**
 * 把宏实体换算成列表条目。
 *
 * 回放总时长按各步骤的手势时长与等待时长累加后向上取整到秒，避免有步骤的宏显示为 0 秒。
 *
 * @param categories 用户自建分类
 * @return 可渲染的宏条目
 */
private fun RecordMacro.toRow(categories: List<RecordCategory>): RecordMacroRow {
    val totalMillis = steps.sumOf { it.durationMs + it.delayMs }
    return RecordMacroRow(
        id = id,
        name = name,
        categoryId = categoryId,
        categoryName = categories.firstOrNull { it.id == categoryId }?.name,
        stepCount = steps.size,
        durationSeconds = ((totalMillis + 999L) / 1_000L).toInt(),
        enabled = enabled,
    )
}