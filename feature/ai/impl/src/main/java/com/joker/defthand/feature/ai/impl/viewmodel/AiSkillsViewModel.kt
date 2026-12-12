package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.impl.model.AiSkillItem
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillCatalogRepository
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillDiscoveryResult
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillInstallErrorCode
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillInstallResult
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillRemoveResult
import com.joker.defthand.feature.ai.impl.state.AiSkillsUiState
import com.joker.defthand.feature.ai.impl.state.SkillInstallSheetState
import com.joker.defthand.feature.ai.impl.state.SkillZipImportState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.model.AiSkillCandidateItem
import com.joker.defthand.feature.ai.impl.model.PendingSkillImportReplacement
import com.joker.defthand.feature.ai.impl.model.AiSkillNotice
import com.joker.defthand.feature.ai.impl.model.AiSkillDetail
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 技能列表页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；技能条目、详情弹层、安装弹层与结果提示都是独立业务状态。
 * 所有技能数据都经 [SkillCatalogRepository] 获取，页面不接触技能目录、压缩包与网络。
 *
 * 安装弹层是一个带异步步骤的流程，覆盖同名技能时先进入待确认状态，由用户决定是否覆盖，
 * 避免一次误触直接替换已安装内容。
 *
 * @param catalogRepository 技能管理仓库
 * @author Joker.X
 */
@HiltViewModel
internal class AiSkillsViewModel @Inject constructor(
    private val catalogRepository: SkillCatalogRepository,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiSkillsUiState>(AiSkillsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiSkillsUiState> = _uiState.asStateFlow()

    /** 技能条目可变状态源。 */
    private val _skills = MutableStateFlow<List<AiSkillItem>>(emptyList())

    /** 对外暴露的技能条目，安装技能排在前面。 */
    val skills: StateFlow<List<AiSkillItem>> = _skills.asStateFlow()

    /** 当前打开的技能详情，null 表示详情弹层关闭。 */
    private val _detail = MutableStateFlow<AiSkillDetail?>(null)

    /** 对外暴露的技能详情。 */
    val detail: StateFlow<AiSkillDetail?> = _detail.asStateFlow()

    /** 等待确认卸载的技能，null 表示没有待确认卸载。 */
    private val _pendingUninstall = MutableStateFlow<AiSkillItem?>(null)

    /** 对外暴露的待确认卸载技能。 */
    val pendingUninstall: StateFlow<AiSkillItem?> = _pendingUninstall.asStateFlow()

    /** 本地技能包导入状态。 */
    private val _zipImportState = MutableStateFlow<SkillZipImportState>(SkillZipImportState.Idle)

    /** 对外暴露的本地导入状态。 */
    val zipImportState: StateFlow<SkillZipImportState> = _zipImportState.asStateFlow()

    /** 等待确认覆盖的本地导入，null 表示没有待确认覆盖。 */
    private val _pendingImportReplacement = MutableStateFlow<PendingSkillImportReplacement?>(null)

    /** 对外暴露的待确认覆盖导入。 */
    val pendingImportReplacement: StateFlow<PendingSkillImportReplacement?> =
        _pendingImportReplacement.asStateFlow()

    /** 最近一次操作结果提示，null 表示没有待展示提示。 */
    private val _notice = MutableStateFlow<AiSkillNotice?>(null)

    /** 对外暴露的操作结果提示。 */
    val notice: StateFlow<AiSkillNotice?> = _notice.asStateFlow()

    /** 安装弹层是否展示。 */
    private val _installVisible = MutableStateFlow(false)

    /** 对外暴露的安装弹层展示状态。 */
    val installVisible: StateFlow<Boolean> = _installVisible.asStateFlow()

    /** 安装弹层中填写的仓库地址。 */
    private val _repositoryInput = MutableStateFlow("")

    /** 对外暴露的仓库地址输入。 */
    val repositoryInput: StateFlow<String> = _repositoryInput.asStateFlow()

    /** 安装弹层当前阶段。 */
    private val _installState = MutableStateFlow<SkillInstallSheetState>(SkillInstallSheetState.Idle)

    /** 对外暴露的安装弹层阶段。 */
    val installState: StateFlow<SkillInstallSheetState> = _installState.asStateFlow()

    /** 等待用户确认覆盖的候选技能，null 表示没有待确认覆盖。 */
    private val _pendingReplace = MutableStateFlow<AiSkillCandidateItem?>(null)

    /** 对外暴露的待确认覆盖候选。 */
    val pendingReplace: StateFlow<AiSkillCandidateItem?> = _pendingReplace.asStateFlow()

    init {
        loadSkills()
    }

    /** 重新读取技能目录，用于读取失败后的重试。 */
    fun onRetry() = loadSkills()

    /**
     * 更新技能启用状态。
     *
     * 先写配置再更新内存条目，界面无需等待持久化完成即可反映开关结果。
     *
     * @param skill 技能条目
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onSkillEnabledChange(skill: AiSkillItem, enabled: Boolean) {
        catalogRepository.setEnabled(skill.id, enabled)
        _skills.value = _skills.value.map { item ->
            if (item.id == skill.id) item.copy(enabled = enabled) else item
        }
    }

    /**
     * 打开技能详情。
     *
     * 详情先以空正文展示元数据，正文读取完成后再补齐，避免等待磁盘读取才响应点击。
     *
     * @param skill 技能条目
     * @author Joker.X
     */
    fun onSkillClick(skill: AiSkillItem) {
        _detail.value = AiSkillDetail(skill = skill, body = "")
        viewModelScope.launch {
            val body = catalogRepository.readBody(skill.id).orEmpty()
            val current = _detail.value ?: return@launch
            if (current.skill.id != skill.id) return@launch
            _detail.value = current.copy(body = body)
        }
    }

    /** 关闭技能详情弹层。 */
    fun onDetailDismiss() {
        _detail.value = null
    }

    /**
     * 请求卸载技能。
     *
     * 卸载会删除已安装文件，先记录待确认技能，由弹窗二次确认后再执行；内置技能不可卸载。
     *
     * @param skill 技能条目
     * @author Joker.X
     */
    fun onUninstallRequest(skill: AiSkillItem) {
        if (!skill.removable) return
        _pendingUninstall.value = skill
    }

    /** 取消卸载。 */
    fun onUninstallCancel() {
        _pendingUninstall.value = null
    }

    /** 确认卸载待确认的技能。 */
    fun onUninstallConfirm() {
        val skill = _pendingUninstall.value ?: return
        _pendingUninstall.value = null
        performUninstall(skill)
    }

    /**
     * 执行卸载。
     *
     * 仓储返回失败时只提示原因，不改变列表。
     *
     * @param skill 技能条目
     * @author Joker.X
     */
    private fun performUninstall(skill: AiSkillItem) {
        viewModelScope.launch {
            when (val result = catalogRepository.uninstall(skill.id)) {
                SkillRemoveResult.Success -> {
                    _detail.value = null
                    _notice.value = AiSkillNotice.Uninstalled
                    loadSkills()
                }

                is SkillRemoveResult.Failure ->
                    _notice.value = AiSkillNotice.Failed(result.error.message)
            }
        }
    }

    /** 打开安装弹层并重置流程状态。 */
    fun onInstallClick() {
        // 本地导入进行中不打开第二个安装入口，避免两个事务同时改动技能目录。
        if (_zipImportState.value == SkillZipImportState.Running) return
        _installVisible.value = true
        _installState.value = SkillInstallSheetState.Idle
        _pendingReplace.value = null
    }

    /**
     * 导入系统文件选择器选中的本地技能包。
     *
     * URI 以字符串接收，页面层不解析存储地址；无法读取、不是技能包、结构损坏与同名冲突
     * 都由同一安装入口给出原因，其中同名冲突转成覆盖确认，确认后按同一份文件重试。
     *
     * @param uri 系统文件选择器返回的 content URI 字符串
     * @author Joker.X
     */
    fun onImportZip(uri: String) {
        if (_zipImportState.value == SkillZipImportState.Running) return
        viewModelScope.launch { runZipImport(uri = uri, replaceExisting = false) }
    }

    /** 确认覆盖同名技能，按同一份技能包重新安装。 */
    fun onImportReplaceConfirm() {
        val pending = _pendingImportReplacement.value ?: return
        _pendingImportReplacement.value = null
        viewModelScope.launch { runZipImport(uri = pending.uri, replaceExisting = true) }
    }

    /** 放弃覆盖同名技能。 */
    fun onImportReplaceCancel() {
        _pendingImportReplacement.value = null
    }

    /** 关闭安装弹层并重置流程状态。 */
    fun onInstallDismiss() {
        _installVisible.value = false
        _installState.value = SkillInstallSheetState.Idle
        _pendingReplace.value = null
    }

    /**
     * 更新仓库地址输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onRepositoryInputChange(value: String) {
        _repositoryInput.value = value
    }

    /** 检查输入的仓库并列出可安装技能。 */
    fun onInspect() {
        val repository = _repositoryInput.value.trim()
        if (repository.isEmpty()) {
            _installState.value = SkillInstallSheetState.Failed("先填写要检查的仓库地址。")
            return
        }
        viewModelScope.launch {
            _installState.value = SkillInstallSheetState.Inspecting
            when (val result = catalogRepository.inspect(repository)) {
                is SkillDiscoveryResult.Success -> _installState.value = SkillInstallSheetState.Candidates(
                    repository = result.repository,
                    ref = result.ref,
                    items = result.candidates.map { candidate ->
                        AiSkillCandidateItem(
                            id = candidate.id,
                            relativePath = candidate.relativePath,
                        )
                    },
                )

                is SkillDiscoveryResult.Failure ->
                    _installState.value = SkillInstallSheetState.Failed(result.error.message)
            }
        }
    }

    /**
     * 安装选中的候选技能。
     *
     * 目标已存在时不直接覆盖，而是进入待确认覆盖状态，由用户确认后带覆盖标记重试。
     *
     * @param candidate 候选技能
     * @param replaceExisting 是否覆盖同名技能
     * @author Joker.X
     */
    fun onCandidateInstall(candidate: AiSkillCandidateItem, replaceExisting: Boolean = false) {
        val state = _installState.value
        if (state !is SkillInstallSheetState.Candidates) return
        viewModelScope.launch {
            _installState.value = SkillInstallSheetState.Installing
            when (
                val result = catalogRepository.install(
                    repository = state.repository,
                    ref = state.ref,
                    relativePath = candidate.relativePath,
                    replaceExisting = replaceExisting,
                )
            ) {
                is SkillInstallResult.Success -> {
                    _pendingReplace.value = null
                    _installVisible.value = false
                    _installState.value = SkillInstallSheetState.Idle
                    _notice.value = AiSkillNotice.Installed
                    loadSkills()
                }

                is SkillInstallResult.Failure -> {
                    if (result.error.code == SkillInstallErrorCode.TARGET_EXISTS) {
                        _pendingReplace.value = candidate
                        _installState.value = state
                    } else {
                        _pendingReplace.value = null
                        _installState.value = SkillInstallSheetState.Failed(result.error.message)
                    }
                }
            }
        }
    }

    /** 确认覆盖同名技能。 */
    fun onReplaceConfirm() {
        val candidate = _pendingReplace.value ?: return
        _pendingReplace.value = null
        onCandidateInstall(candidate, replaceExisting = true)
    }

    /** 放弃覆盖同名技能。 */
    fun onReplaceCancel() {
        _pendingReplace.value = null
    }

    /**
     * 执行一次本地导入。
     *
     * @param uri 技能包 content URI
     * @param replaceExisting 目标已存在时是否覆盖
     * @author Joker.X
     */
    private suspend fun runZipImport(uri: String, replaceExisting: Boolean) {
        _zipImportState.value = SkillZipImportState.Running
        val result = catalogRepository.importArchive(uri = uri, replaceExisting = replaceExisting)
        _zipImportState.value = SkillZipImportState.Idle
        when (result) {
            is SkillInstallResult.Success -> {
                _notice.value = AiSkillNotice.Installed
                loadSkills()
            }

            is SkillInstallResult.Failure -> {
                val conflictingId = result.skillId
                if (!replaceExisting &&
                    result.error.code == SkillInstallErrorCode.TARGET_EXISTS &&
                    conflictingId != null
                ) {
                    _pendingImportReplacement.value = PendingSkillImportReplacement(
                        skillId = conflictingId,
                        uri = uri,
                    )
                } else {
                    _notice.value = AiSkillNotice.Failed(result.error.message)
                }
            }
        }
    }

    /** 消费操作结果提示，避免重复弹出。 */
    fun onNoticeConsumed() {
        _notice.value = null
    }

    /** 读取技能目录并进入对应页面阶段。 */
    private fun loadSkills() {
        viewModelScope.launch {
            _uiState.value = AiSkillsUiState.Loading
            catalogRepository.prepare()
            catalogRepository.loadSkills()
                .onSuccess { items ->
                    _skills.value = items
                    _uiState.value = if (items.isEmpty()) {
                        AiSkillsUiState.Empty
                    } else {
                        AiSkillsUiState.Success
                    }
                }
                .onFailure {
                    _uiState.value = AiSkillsUiState.Error
                }
        }
    }
}
