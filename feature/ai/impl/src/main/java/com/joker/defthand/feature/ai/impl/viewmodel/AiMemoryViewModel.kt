package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.impl.R
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.model.AiMemoryConfirmation
import com.joker.defthand.feature.ai.impl.model.AiMemoryContentChunker
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeKind
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryMutation
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryScope
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryStore
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryWriteResult
import com.joker.defthand.feature.ai.impl.state.AiMemoryUiState
import com.joker.defthand.feature.ai.impl.runtime.chat.MindSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.chat.MindPulse
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 记忆管理页 ViewModel。
 *
 * 页面按作用域展示记忆条目，支持查看、编辑、删除与清空。读写全部经过
 * [AgentMemoryRepository]：作用域隔离、版本前置条件与容量上限由仓库统一实施，页面不直接访问
 * 键值存储。作用域枚举取自 [AgentMemoryStore] 的键列表，因为仓库只暴露当前作用域的内容。
 *
 * 页面阶段由 [uiState] 承载；条目列表、选中条目、编辑草稿、保存状态与操作提示都是独立业务状态。
 * 保存与删除在写入前重新读取当前内容，草稿基于旧内容时放弃写入并重新加载，避免覆盖其他写入方。
 *
 * @param mindSettings 后台感知与通知设置
 * @param organizer 手动整理服务
 * @param tools 对话工具开关与持久化状态
 * @param memoryStore 记忆存储后端，用于枚举已写入的作用域
 * @param globalMemory 全局作用域记忆仓库，与工具执行层共享同一实例
 * @author Joker.X
 */
@HiltViewModel
internal class AiMemoryViewModel @Inject constructor(
    private val mindSettings: MindSettingsRepository,
    private val organizer: MindPulse,
    private val tools: AiToolCatalogState,
    private val memoryStore: AgentMemoryStore,
    private val globalMemory: AgentMemoryRepository,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiMemoryUiState>(AiMemoryUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiMemoryUiState> = _uiState.asStateFlow()

    /** 记忆条目可变状态源。 */
    private val _scopeEntries = MutableStateFlow<List<AiMemoryScopeEntry>>(emptyList())

    /** 对外暴露的按作用域分组的记忆条目，顺序为分组与作用域名称。 */
    val scopeEntries: StateFlow<List<AiMemoryScopeEntry>> = _scopeEntries.asStateFlow()

    /** 当前选中条目可变状态源。 */
    private val _selectedEntry = MutableStateFlow(globalPlaceholder())

    /** 对外暴露的当前选中条目，空内容时指向全局作用域。 */
    val selectedEntry: StateFlow<AiMemoryScopeEntry> = _selectedEntry.asStateFlow()

    /** 单文档表单，作用域切换时重新加载基准。 */
    private val form = FormController<String, Unit, String>("") { content ->
        memoryDraftError(content)?.let { mapOf(Unit to string(it)) }.orEmpty()
    }

    /** 表单确认独立于删除确认。 */
    val formConfirmation = form.confirmation

    /** 文档校验错误。 */
    val formErrors = form.errors

    /** 放弃草稿后切换的作用域，空值表示退出页面。 */
    private var pendingScope: String? = null

    /** 对外暴露的编辑草稿。 */
    val draft: StateFlow<String> = form.value

    /** 草稿字节数可变状态源。 */
    private val _draftByteSize = MutableStateFlow(0)

    /** 对外暴露的草稿 UTF-8 字节数，用于容量展示与保存校验。 */
    val draftByteSize: StateFlow<Int> = _draftByteSize.asStateFlow()

    /** 保存中标记可变状态源。 */
    private val _isSaving = MutableStateFlow(false)

    /** 对外暴露的保存中标记。 */
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    /** 待确认删除操作可变状态源。 */
    private val _confirmation = MutableStateFlow<AiMemoryConfirmation?>(null)

    /** 对外暴露的待确认删除操作，为空表示没有待确认的操作。 */
    val confirmation: StateFlow<AiMemoryConfirmation?> = _confirmation.asStateFlow()

    /** 操作结果提示可变状态源。 */
    private val _notice = MutableStateFlow<String?>(null)

    /** 对外暴露的操作结果提示，为空表示不展示提示。 */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /** 单个作用域的容量上限（字节），用于文档头部的用量展示。 */
    val maxByteSize: Int = AgentMemoryRepository.MAX_CONTENT_BYTES

    /** 当前选中作用域标识，用于重新加载后恢复选中项。 */
    private var selectedStorageKey: String = AgentMemoryScope.Global.storageKey

    /** 进行中的读取任务，新的读取会取消上一次读取，避免旧结果覆盖新结果。 */
    private var loadJob: Job? = null

    /** 对外暴露的未保存改动标记。 */
    val hasUnsavedChanges = form.isDirty

    /** 对外暴露的保存可用标记。 */
    val canSave: StateFlow<Boolean> =
        combine(hasUnsavedChanges, _draftByteSize, _isSaving) { dirty, bytes, saving ->
            !saving && dirty && bytes <= AgentMemoryRepository.MAX_CONTENT_BYTES
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = false,
        )

    /** 手动整理运行标记及最近一次结果。 */
    private val _pulse = MutableStateFlow<Pair<Boolean, String?>>(false to null)

    /** 页面状态条。 */
    val pulse = _pulse.asStateFlow()

    /** 防止重复触发，完成后保留当前页面和编辑草稿。 */
    fun organize() {
        if (_pulse.value.first || _isSaving.value) return
        _pulse.value = true to string(R.string.studio_running)
        viewModelScope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    organizer.organize {
                        _pulse.value = true to string(R.string.studio_retry)
                        kotlinx.coroutines.delay(15_000)
                        withContext(Dispatchers.Main) {
                            while (_isSaving.value || form.isDirty.value) kotlinx.coroutines.delay(1000)
                        }
                        _pulse.value = true to string(R.string.studio_running)
                    }
                }
                _pulse.value = false to if (count == 0) string(R.string.studio_quiet) else string(R.string.studio_updated, count)
                if (count > 0) {
                    while (_isSaving.value) kotlinx.coroutines.delay(100)
                    load(keepDraft = true)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _pulse.value = false to string(if (organizer.allowed()) R.string.studio_failed else R.string.studio_denied)
            }
        }
    }

    /** 感知偏好与工具开关使用同一编辑会话。 */
    private val settingsEditor = MindSettingsEditor(viewModelScope, mindSettings, tools)

    /** @param show 显示感知与通知表单 */
    fun openSettings(show: MindSettingsPresenter) = settingsEditor.open(show)

    init {
        viewModelScope.launch { tools.load() }
        refresh()
    }

    /**
     * 重新读取全部作用域的记忆内容。
     *
     * @author Joker.X
     */
    fun refresh() {
        _uiState.value = AiMemoryUiState.Loading
        load(keepDraft = form.isDirty.value)
    }

    /**
     * 选中一个作用域条目，并把该条目的内容回填到草稿。
     *
     * @param storageKey 作用域标识
     * @author Joker.X
     */
    fun onSelectScope(storageKey: String) {
        val entry = _scopeEntries.value.firstOrNull { it.storageKey == storageKey } ?: return
        if (entry.storageKey == _selectedEntry.value.storageKey) return
        if (_isSaving.value) return
        if (form.isDirty.value) {
            pendingScope = storageKey
            form.requestDiscard()
            return
        }
        selectedStorageKey = entry.storageKey
        _selectedEntry.value = entry
        form.load(entry.content)
        _draftByteSize.value = entry.byteSize
        _notice.value = null
    }

    /**
     * 更新编辑草稿。
     *
     * @param value 草稿内容
     * @author Joker.X
     */
    fun onDraftChange(value: String) {
        if (_isSaving.value) return
        form.update(value)
        _draftByteSize.value = value.toByteArray(Charsets.UTF_8).size
        _notice.value = null
    }

    /** @return 是否可以直接退出页面 */
    fun requestExit(): Boolean {
        if (_isSaving.value) return false
        if (!form.isDirty.value) return true
        pendingScope = null
        form.requestDiscard()
        return false
    }

    /** 请求恢复当前文档。 */
    fun requestReset() {
        if (!_isSaving.value) form.requestReset()
    }

    /** 确认恢复当前文档。 */
    fun onDiscardDraft() {
        if (_isSaving.value || !form.confirmReset()) return
        form.reset()
        _draftByteSize.value = _selectedEntry.value.byteSize
    }

    /** @return 确认放弃后是否需要关闭页面 */
    fun confirmExit(): Boolean {
        if (_isSaving.value || !form.confirmDiscard()) return false
        val target = pendingScope ?: return true
        pendingScope = null
        form.reset()
        _draftByteSize.value = _selectedEntry.value.byteSize
        onSelectScope(target)
        return false
    }

    /** 取消重置或放弃，不影响删除对话框。 */
    fun dismissFormConfirmation() {
        pendingScope = null
        form.dismissConfirmation()
    }

    /**
     * 请求清空全部作用域的记忆。
     *
     * @author Joker.X
     */
    fun onRequestClearAll() {
        if (_isSaving.value || _scopeEntries.value.none { it.content.isNotEmpty() }) return
        _confirmation.value = AiMemoryConfirmation.ClearAll
    }

    /**
     * 请求删除单个作用域的记忆。
     *
     * @param storageKey 作用域标识
     * @author Joker.X
     */
    fun onRequestDeleteScope(storageKey: String) {
        if (_isSaving.value) return
        val entry = _scopeEntries.value.firstOrNull { it.storageKey == storageKey } ?: return
        _confirmation.value = AiMemoryConfirmation.DeleteScope(
            storageKey = entry.storageKey,
            kind = entry.kind,
            label = entry.label,
        )
    }

    /**
     * 确认并执行待确认的删除操作。
     *
     * @author Joker.X
     */
    fun onConfirmDeletion() {
        val pending = _confirmation.value ?: return
        _confirmation.value = null
        when (pending) {
            AiMemoryConfirmation.ClearAll -> clearAllScopes()
            is AiMemoryConfirmation.DeleteScope -> deleteScope(pending.storageKey)
        }
    }

    /**
     * 关闭待确认对话框，不执行删除。
     *
     * @author Joker.X
     */
    fun onDismissConfirmation() {
        _confirmation.value = null
    }

    /**
     * 关闭操作结果提示。
     *
     * @author Joker.X
     */
    fun onDismissNotice() {
        _notice.value = null
    }

    /**
     * 保存当前草稿。
     *
     * 写入前先校验单作用域的字节与行数上限，以及单行长度是否超过单次写入上限；校验通过后整篇提交。
     *
     * @author Joker.X
     */
    fun onSave() {
        if (_isSaving.value || !form.isDirty.value || form.validate() != null) return
        val entry = _selectedEntry.value
        val scope = scopeOf(entry.storageKey) ?: return
        val target = draft.value
        _isSaving.value = true
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { writeScope(scope, entry, target) }
            applyWriteOutcome(outcome, R.string.ai_memory_saved)
        }
    }

    /**
     * 执行读取并刷新页面状态。
     *
     * @param keepDraft 是否保留当前未保存的草稿
     * @author Joker.X
     */
    private fun load(keepDraft: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            // 写入锁覆盖重新读取基准的过程，防止回填覆盖新输入。
            try {
                val entries = withContext(Dispatchers.IO) { readScopeEntries() }
                applyEntries(entries, keepDraft)
                _isSaving.value = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _isSaving.value = false
                _uiState.value = AiMemoryUiState.Error
            }
        }
    }

    /**
     * 应用读取结果：更新条目、恢复选中项与草稿，并推导页面阶段。
     *
     * @param entries 读取到的记忆条目
     * @param keepDraft 是否保留当前未保存的草稿
     * @author Joker.X
     */
    private fun applyEntries(entries: List<AiMemoryScopeEntry>, keepDraft: Boolean) {
        _scopeEntries.value = entries
        val previous = _selectedEntry.value
        val next = entries.firstOrNull { it.storageKey == selectedStorageKey }
            ?: entries.firstOrNull { it.kind == AiMemoryScopeKind.GLOBAL }
            ?: entries.firstOrNull()
            ?: globalPlaceholder()
        selectedStorageKey = next.storageKey
        // 同一作用域仍有未保存内容时保留草稿，其余情况以仓库内容回填。
        val keepCurrentDraft = keepDraft &&
            previous.storageKey == next.storageKey &&
            draft.value != previous.content
        _selectedEntry.value = next
        if (keepCurrentDraft && previous.content != next.content) {
            // 刷新基准时保留未提交的草稿。
            val current = draft.value
            form.load(next.content)
            form.update(current)
        } else if (!keepCurrentDraft) {
            form.load(next.content)
            _draftByteSize.value = next.byteSize
        }
        _uiState.value = if (entries.isEmpty()) AiMemoryUiState.Empty else AiMemoryUiState.Success
    }

    /**
     * 读取全部已写入作用域的记忆条目。
     *
     * @return 按分组与名称排序的记忆条目
     * @author Joker.X
     */
    private fun readScopeEntries(): List<AiMemoryScopeEntry> =
        (listOf(AgentMemoryScope.Global, AgentMemoryScope.Focus, AgentMemoryScope.Rapport) +
            memoryStore.keys().mapNotNull(::scopeOfKey))
            .distinctBy { it.storageKey }
            .map { scope -> checkNotNull(readEntry(scope)) }
            .sortedBy { it.kind.ordinal }

    /**
     * 读取单个作用域的记忆条目。
     *
     * @param scope 目标作用域
     * @return 记忆条目，读取失败时返回空
     * @author Joker.X
     */
    private fun readEntry(scope: AgentMemoryScope): AiMemoryScopeEntry? {
        val snapshot = runCatching { repositoryOf(scope).snapshot() }.getOrNull() ?: return null
        return AiMemoryScopeEntry(
            storageKey = scope.storageKey,
            kind = kindOf(scope),
            label = scope.label,
            content = snapshot.content,
            history = repositoryOf(scope).history(),
            byteSize = snapshot.byteSize,
            lineCount = snapshot.lineCount,
        )
    }

    /**
     * 保存单个作用域的草稿。
     *
     * @param scope 目标作用域
     * @param entry 页面持有的条目快照
     * @param content 待写入的完整内容
     * @return 写入结果
     * @author Joker.X
     */
    private fun writeScope(
        scope: AgentMemoryScope,
        entry: AiMemoryScopeEntry,
        content: String,
    ): MemoryWriteOutcome {
        val repository = repositoryOf(scope)
        val current = runCatching { repository.snapshot() }.getOrElse {
            return MemoryWriteOutcome.Failure(string(R.string.ai_memory_load_failed))
        }
        // 草稿基于页面读取时的内容：内容已变化时交由页面重新加载，不覆盖其他写入方。
        if (current.content != entry.content) return MemoryWriteOutcome.Conflict
        return outcomeOf(repository.saveDocument(current.revision, content))
    }

    /**
     * 删除单个作用域的记忆。
     *
     * @param storageKey 作用域标识
     * @author Joker.X
     */
    private fun deleteScope(storageKey: String) {
        val entry = _scopeEntries.value.firstOrNull { it.storageKey == storageKey } ?: return
        val scope = scopeOf(storageKey) ?: return
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { clearScope(scope, entry) }
            applyWriteOutcome(outcome, R.string.ai_memory_deleted, storageKey != selectedStorageKey)
        }
    }

    /**
     * 清空全部作用域的记忆。
     *
     * @author Joker.X
     */
    private fun clearAllScopes() {
        val entries = _scopeEntries.value.filter { it.content.isNotEmpty() }
        if (entries.isEmpty() || _isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                var failure: MemoryWriteOutcome = MemoryWriteOutcome.Success
                for (entry in entries) {
                    val scope = scopeOf(entry.storageKey) ?: continue
                    failure = clearScope(scope, entry)
                    if (failure != MemoryWriteOutcome.Success) break
                }
                failure
            }
            applyWriteOutcome(outcome, R.string.ai_memory_cleared)
        }
    }

    /**
     * 清空单个作用域的记忆。
     *
     * @param scope 目标作用域
     * @param entry 页面持有的条目快照
     * @return 写入结果
     * @author Joker.X
     */
    private fun clearScope(scope: AgentMemoryScope, entry: AiMemoryScopeEntry): MemoryWriteOutcome {
        val repository = repositoryOf(scope)
        val current = runCatching { repository.snapshot() }.getOrElse {
            return MemoryWriteOutcome.Failure(string(R.string.ai_memory_load_failed))
        }
        if (current.content != entry.content) return MemoryWriteOutcome.Conflict
        return outcomeOf(repository.write(AgentMemoryMutation.Clear(current.revision)))
    }

    /**
     * 把写入结果映射为页面处理结果。
     *
     * @param result 仓库写入结果
     * @return 页面处理结果
     * @author Joker.X
     */
    private fun outcomeOf(result: AgentMemoryWriteResult): MemoryWriteOutcome = when (result) {
        is AgentMemoryWriteResult.Success -> MemoryWriteOutcome.Success
        is AgentMemoryWriteResult.Conflict -> MemoryWriteOutcome.Conflict
        is AgentMemoryWriteResult.Failure -> MemoryWriteOutcome.Failure(result.message)
    }

    /**
     * 根据写入结果更新提示并重新加载。
     *
     * @param outcome 页面处理结果
     * @param preserveOtherScope 是否保留其他作用域的草稿
     * @param successMessageResId 写入成功时的提示文案资源
     * @author Joker.X
     */
    private fun applyWriteOutcome(
        outcome: MemoryWriteOutcome,
        @StringRes successMessageResId: Int,
        preserveOtherScope: Boolean = false,
    ) {
        when (outcome) {
            MemoryWriteOutcome.Success -> {
                _notice.value = if (successMessageResId == R.string.ai_memory_saved) null else string(successMessageResId)
                load(keepDraft = preserveOtherScope)
            }

            MemoryWriteOutcome.Conflict -> {
                _notice.value = string(R.string.ai_memory_conflict)
                load(keepDraft = true)
            }

            is MemoryWriteOutcome.Failure -> {
                // 写入失败时保留草稿，避免用户重新输入。
                _notice.value = outcome.message
                load(keepDraft = true)
            }
        }
    }

    /**
     * 返回绑定到指定作用域的记忆仓库。
     *
     * 全局作用域复用工具执行层注册的仓库实例，与会话内的记忆工具共享写入锁；会话与命名空间作用域
     * 按需构造，作用域隔离、版本前置条件与容量上限仍由仓库统一实施。
     *
     * @param scope 目标作用域
     * @return 目标作用域的记忆仓库
     * @author Joker.X
     */
    private fun repositoryOf(scope: AgentMemoryScope): AgentMemoryRepository =
        if (scope == AgentMemoryScope.Global) {
            globalMemory
        } else {
            globalMemory.scoped(scope)
        }

    /**
     * 解析存储键对应的作用域。
     *
     * @param key 存储键
     * @return 作用域，键不属于记忆存储或名称非法时返回空
     * @author Joker.X
     */
    private fun scopeOfKey(key: String): AgentMemoryScope? {
        if (!key.startsWith(AgentMemoryRepository.STORAGE_KEY_PREFIX)) return null
        return scopeOf(key.removePrefix(AgentMemoryRepository.STORAGE_KEY_PREFIX))
    }

    /**
     * 解析作用域标识对应的作用域。
     *
     * @param storageKey 作用域标识
     * @return 作用域，标识无法识别或名称非法时返回空
     * @author Joker.X
     */
    private fun scopeOf(storageKey: String): AgentMemoryScope? = when {
        storageKey == AgentMemoryScope.Global.storageKey -> AgentMemoryScope.Global
        storageKey.startsWith(SESSION_STORAGE_PREFIX) -> runCatching {
            AgentMemoryScope.Session(storageKey.removePrefix(SESSION_STORAGE_PREFIX))
        }.getOrNull()

        storageKey.startsWith(NAMESPACE_STORAGE_PREFIX) -> runCatching {
            AgentMemoryScope.Namespace(storageKey.removePrefix(NAMESPACE_STORAGE_PREFIX))
        }.getOrNull()

        else -> AgentMemoryScope.personal(storageKey)
    }

    /**
     * 返回作用域对应的页面分组。
     *
     * @param scope 目标作用域
     * @return 页面分组
     * @author Joker.X
     */
    private fun kindOf(scope: AgentMemoryScope): AiMemoryScopeKind = when (scope) {
        AgentMemoryScope.Focus, AgentMemoryScope.Rapport -> AiMemoryScopeKind.PERSONAL
        is AgentMemoryScope.Brief -> AiMemoryScopeKind.BRIEF
        is AgentMemoryScope.Global -> AiMemoryScopeKind.GLOBAL
        is AgentMemoryScope.Session -> AiMemoryScopeKind.SESSION
        is AgentMemoryScope.Namespace -> AiMemoryScopeKind.NAMESPACE
    }

    /**
     * 返回全局作用域的占位条目。
     *
     * 用于尚未写入任何记忆时展示全局文档，使用户可以直接开始记录。
     *
     * @return 内容为空的全局记忆条目
     * @author Joker.X
     */
    private fun globalPlaceholder(): AiMemoryScopeEntry = AiMemoryScopeEntry(
        storageKey = AgentMemoryScope.Global.storageKey,
        kind = AiMemoryScopeKind.GLOBAL,
        label = AgentMemoryScope.Global.label,
        content = "",
        byteSize = 0,
        lineCount = 0,
    )

    /**
     * 解析字符串资源。
     *
     * @param resId 字符串资源 ID
     * @param formatArgs 格式化参数
     * @return 解析后的文本
     * @author Joker.X
     */
    private fun string(@StringRes resId: Int, vararg formatArgs: Any): String =
        AppRuntimeContext.application.getString(resId, *formatArgs)

    /** 作用域标识的会话前缀，与 [AgentMemoryScope.Session] 的存储键布局一致。 */
    private companion object {

        /** 会话作用域标识前缀。 */
        const val SESSION_STORAGE_PREFIX = "session/"

        /** 命名空间作用域标识前缀。 */
        const val NAMESPACE_STORAGE_PREFIX = "namespace/"

        /** 派生状态流在无订阅者后保持活跃的时长（毫秒）。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * 记忆写入的页面处理结果。
 *
 * @author Joker.X
 */
private sealed interface MemoryWriteOutcome {

    /** 写入成功。 */
    data object Success : MemoryWriteOutcome

    /** 记忆内容已被其他写入方修改，本次未写入。 */
    data object Conflict : MemoryWriteOutcome

    /**
     * 写入失败。
     *
     * @param message 失败说明
     * @author Joker.X
     */
    data class Failure(
        val message: String,
    ) : MemoryWriteOutcome
}


/**
 * 校验文档容量、行数与单行写入限制。
 * @param content 编辑内容
 * @return 错误文案资源，允许保存时为空
 */
@StringRes
internal fun memoryDraftError(content: String): Int? = when {
    content.toByteArray(Charsets.UTF_8).size > AgentMemoryRepository.MAX_CONTENT_BYTES ->
        R.string.ai_memory_over_capacity
    content.count { it == '\n' } >= AgentMemoryRepository.MAX_LINES ->
        R.string.ai_memory_over_lines
    AiMemoryContentChunker.hasOverlongLine(content) ->
        R.string.ai_memory_line_too_long
    else -> null
}
