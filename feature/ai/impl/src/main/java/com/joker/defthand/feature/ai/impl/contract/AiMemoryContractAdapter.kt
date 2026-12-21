package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.feature.ai.impl.model.AiMemoryConfirmation
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.state.AiMemoryUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiMemoryViewModel
import kotlinx.coroutines.flow.StateFlow

/**
 * 记忆管理页契约适配器。
 *
 * 把 [AiMemoryViewModel] 的公开状态与事件原样转发给 [AiMemoryContract]，不承载业务判断。
 *
 * @param viewModel 记忆管理页 ViewModel
 */
internal class AiMemoryContractAdapter(
    private val viewModel: AiMemoryViewModel,
) : AiMemoryContract {

    /** 页面阶段。 */
    override val uiState: StateFlow<AiMemoryUiState> = viewModel.uiState

    /** 按作用域分组的记忆条目。 */
    override val scopeEntries: StateFlow<List<AiMemoryScopeEntry>> = viewModel.scopeEntries

    /** 当前选中的作用域条目。 */
    override val selectedEntry: StateFlow<AiMemoryScopeEntry> = viewModel.selectedEntry

    /** 编辑草稿。 */
    override val draft: StateFlow<String> = viewModel.draft

    /** 草稿的 UTF-8 字节数。 */
    override val draftByteSize: StateFlow<Int> = viewModel.draftByteSize

    /** 是否正在写入记忆。 */
    override val isSaving: StateFlow<Boolean> = viewModel.isSaving

    /** 是否存在未保存改动。 */
    override val hasUnsavedChanges: StateFlow<Boolean> = viewModel.hasUnsavedChanges

    /** 当前草稿是否允许保存。 */
    override val canSave: StateFlow<Boolean> = viewModel.canSave

    /** 关闭表单确认。 */
    override fun dismissFormConfirmation() = viewModel.dismissFormConfirmation()

    /** 请求重置草稿。 */
    override fun requestReset() = viewModel.requestReset()

    /** @return 放弃草稿后是否退出 */
    override fun confirmExit(): Boolean = viewModel.confirmExit()

    /** @return 是否允许直接返回 */
    override fun requestExit(): Boolean = viewModel.requestExit()

    /** 当前文档错误。 */
    override val formErrors: StateFlow<Map<Unit, String>> = viewModel.formErrors

    /** 表单确认状态。 */
    override val formConfirmation: StateFlow<FormConfirmation> = viewModel.formConfirmation

    /** 单作用域容量上限（字节）。 */
    override val maxByteSize: Int = viewModel.maxByteSize

    /** 待确认的删除操作。 */
    override val confirmation: StateFlow<AiMemoryConfirmation?> = viewModel.confirmation

    /** 写入结果提示。 */
    override val notice: StateFlow<String?> = viewModel.notice

    /** 重新读取记忆。 */
    override fun refresh() = viewModel.refresh()

    /** 选中作用域。 */
    override fun onSelectScope(storageKey: String) = viewModel.onSelectScope(storageKey)

    /** 更新编辑草稿。 */
    override fun onDraftChange(value: String) = viewModel.onDraftChange(value)

    /** 放弃当前草稿。 */
    override fun onDiscardDraft() = viewModel.onDiscardDraft()

    /** 保存当前草稿。 */
    override fun onSave() = viewModel.onSave()

    /** 请求清空全部记忆。 */
    override fun onRequestClearAll() = viewModel.onRequestClearAll()

    /** 请求删除单个作用域的记忆。 */
    override fun onRequestDeleteScope(storageKey: String) =
        viewModel.onRequestDeleteScope(storageKey)

    /** 确认待处理的删除操作。 */
    override fun onConfirmDeletion() = viewModel.onConfirmDeletion()

    /** 关闭删除确认。 */
    override fun onDismissConfirmation() = viewModel.onDismissConfirmation()

    /** 关闭写入结果提示。 */
    override fun onDismissNotice() = viewModel.onDismissNotice()
}
