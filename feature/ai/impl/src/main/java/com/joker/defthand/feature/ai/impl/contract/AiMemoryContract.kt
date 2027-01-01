package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.feature.ai.impl.model.AiMemoryConfirmation
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.state.AiMemoryUiState
import kotlinx.coroutines.flow.StateFlow

/**
 * 记忆管理页契约。
 *
 * 只声明页面读取的记忆条目、草稿与保存状态，以及编辑与删除动作；
 * 由 [AiMemoryContractAdapter] 从记忆 ViewModel 转发。
 */
internal interface AiMemoryContract : AiMemoryActions {

    /** 页面阶段：加载中、有内容、空内容或读取失败。 */
    val uiState: StateFlow<AiMemoryUiState>

    /** 按作用域分组的记忆条目。 */
    val scopeEntries: StateFlow<List<AiMemoryScopeEntry>>

    /** 当前选中的作用域条目。 */
    val selectedEntry: StateFlow<AiMemoryScopeEntry>

    /** 编辑草稿。 */
    val draft: StateFlow<String>

    /** 草稿的 UTF-8 字节数。 */
    val draftByteSize: StateFlow<Int>

    /** 是否正在写入记忆。 */
    val isSaving: StateFlow<Boolean>

    /** 是否存在未保存改动。 */
    val hasUnsavedChanges: StateFlow<Boolean>

    /** 当前草稿是否允许保存。 */
    val canSave: StateFlow<Boolean>

    /** 当前文档错误。 */
    val formErrors: StateFlow<Map<Unit, String>>

    /** 表单确认状态。 */
    val formConfirmation: StateFlow<FormConfirmation>

    /** 单作用域容量上限（字节）。 */
    val maxByteSize: Int

    /** 待确认的删除操作，为空表示没有待确认操作。 */
    val confirmation: StateFlow<AiMemoryConfirmation?>

    /** 写入结果提示，为空表示不展示提示。 */
    val notice: StateFlow<String?>
}

/** 记忆页面的操作接口，渲染层不直接读取状态流。 */
internal interface AiMemoryActions {
    /** 关闭表单确认。 */
    fun dismissFormConfirmation()

    /** 请求重置草稿。 */
    fun requestReset()

    /** @return 放弃草稿后是否退出 */
    fun confirmExit(): Boolean

    /** @return 是否允许直接返回 */
    fun requestExit(): Boolean

    /** 重新读取记忆。 */
    fun refresh()

    /**
     * 选中作用域。
     *
     * @param storageKey 作用域标识
     */
    fun onSelectScope(storageKey: String)

    /**
     * 更新编辑草稿。
     *
     * @param value 新的草稿文本
     */
    fun onDraftChange(value: String)

    /** 放弃当前草稿。 */
    fun onDiscardDraft()

    /** 保存当前草稿。 */
    fun onSave()

    /** 请求清空全部记忆。 */
    fun onRequestClearAll()

    /**
     * 请求删除单个作用域的记忆。
     *
     * @param storageKey 作用域标识
     */
    fun onRequestDeleteScope(storageKey: String)

    /** 确认待处理的删除操作。 */
    fun onConfirmDeletion()

    /** 关闭删除确认。 */
    fun onDismissConfirmation()

    /** 关闭写入结果提示。 */
    fun onDismissNotice()
}
