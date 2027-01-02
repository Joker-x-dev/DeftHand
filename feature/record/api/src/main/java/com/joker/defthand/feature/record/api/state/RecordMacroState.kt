package com.joker.defthand.feature.record.api.state

import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.record.api.repository.RecordMacroRepository
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.record.api.model.RecordAppearance
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordMacroSource
import com.joker.defthand.feature.record.api.model.RecordPlayback
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepBounds
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.record.api.R as RecordRes

/**
 * 进行中的录制会话。
 *
 * 录制以时间轴为准：计时从第一次操作开始，直到用户点保存为止，期间所有操作原样记录。
 *
 * @param steps 已录制的操作
 * @param startedAtMillis 第一次操作的时间戳，为空表示尚未产生任何操作
 * @param lastOperationEndMillis 上一次操作的结束时间戳，用于计算操作之间的等待时长
 * @author Joker.X
 */
data class RecordRecording(
    val steps: List<RecordStep>,
    val startedAtMillis: Long? = null,
    val lastOperationEndMillis: Long = 0L,
)

/**
 * 待保存的录制结果。
 *
 * 录制结束进入命名环节时携带步骤与建议名称，命名弹窗读取后展示并允许修改。
 *
 * @param steps 待保存的操作步骤
 * @param suggestedName 建议的宏名称
 * @author Joker.X
 */
data class RecordNamingRequest(
    val steps: List<RecordStep>,
    val suggestedName: String,
)

/**
 * 录制宏进程级状态。
 *
 * 悬浮窗、录制采集与应用内页面共享同一份宏数据与开关状态；
 * 持久化统一经 [RecordMacroRepository]，本对象只维护内存中的只读状态流：
 * 启动时异步水合一次，写入时先更新内存再落盘。
 *
 * 无障碍服务与悬浮窗由系统创建、无法通过 Hilt 注入，因此以进程级单例提供访问入口，
 * 仓库由应用入口在启动时通过 [bind] 注入。
 *
 * @author Joker.X
 */
object RecordMacroState {
    /** 串行写入最新宏列表，防止旧任务覆盖编辑结果。 */
    private val macroWriteLock = Mutex()

    /** 持久化当前宏列表。 */
    private suspend fun persistMacros() = macroWriteLock.withLock {
        recordMacroRepository.saveMacros(_macrosFlow.value)
    }

    /**
     * 保存录制草稿或替换指定版本的步骤。
     * @param draft 录制内容
     * @param original 编辑前的宏，新增时为空
     * @return 存储成功且版本未冲突
     */
    suspend fun saveDraft(draft: RecordMacro, original: RecordMacro? = null): Boolean = saveChange(draft, original)

    /**
     * @param original 待删除的原始录制
     * @return 是否完成删除并回读确认
     */
    suspend fun deleteVerified(original: RecordMacro): Boolean = saveChange(null, original)

    /**
     * @param draft 新版本，空值表示删除
     * @param original 预期原版本，空值表示新增
     * @return 持久化与内存是否一致
     */
    private suspend fun saveChange(draft: RecordMacro?, original: RecordMacro?): Boolean = macroWriteLock.withLock {
        val current = macros
        // 初始读取尚未完成或其他入口仍有待写入的版本时拒绝覆盖。
        if (recordMacroRepository.getMacros() != current) return@withLock false
        if (draft?.steps?.isEmpty() == true || (original != null && original !in current)) return@withLock false
        if (draft != null && original != null && original.id != draft.id) return@withLock false
        if (draft != null && draft.name != original?.name &&
            current.any { it.id != original?.id && it.name.trim() == draft.name.trim() }
        ) return@withLock false
        val next = when {
            draft == null && original != null -> current - original
            draft == null -> return@withLock false
            original == null -> current + draft.copy(id = UUID.randomUUID().toString(), enabled = false)
            else -> current.map { if (it == original) draft else it }
        }
        withContext(NonCancellable) {
            val verified = try {
                recordMacroRepository.saveMacros(next)
                recordMacroRepository.getMacros() == next
            } catch (_: Exception) {
                false
            }
            if (!verified || !_macrosFlow.compareAndSet(current, next)) {
                // 写入校验失败或编辑期间发生并发更新时恢复当前内存版本。
                recordMacroRepository.saveMacros(macros)
                return@withContext false
            }
            if (original == null) selectMacro(next.last().id)
            if (draft == null && _selectedMacroIdFlow.value == original?.id) selectMacro(next.firstOrNull()?.id)
            true
        }
    }


    /** 内置「全部」分类标识。 */
    const val ALL_CATEGORY_ID = "all"

    /** 录制宏仓库，由应用入口在启动时绑定。 */
    private lateinit var recordMacroRepository: RecordMacroRepository

    /**
     * 绑定录制宏仓库。
     *
     * @param repository 录制宏仓库
     * @author Joker.X
     */
    fun bind(repository: RecordMacroRepository) {
        recordMacroRepository = repository
    }

    /**
     * 从仓库水合宏、分类与两个开关。
     *
     * 读取是挂起的，因此启动后短暂窗口内状态仍为默认值；
     * 依赖这些状态的悬浮窗逻辑都以状态流驱动，水合完成后会自行收敛。
     *
     * @author Joker.X
     */
    fun initialize() {
        appScope.launch {
            macroWriteLock.withLock { _macrosFlow.value = recordMacroRepository.getMacros() }
            _categoriesFlow.value = recordMacroRepository.getCategories()
            _selectedMacroIdFlow.value = recordMacroRepository.getSelectedMacroId()
            _serviceEnabledFlow.value = recordMacroRepository.isServiceEnabled()
            _keysVisibleFlow.value = recordMacroRepository.isKeysVisible()
        }
    }

    private val _macrosFlow = MutableStateFlow<List<RecordMacro>>(emptyList())

    /** 全部宏。 */
    val macrosFlow: StateFlow<List<RecordMacro>> = _macrosFlow

    /** 当前分类筛选，默认「全部」。 */
    private val _selectedCategoryIdFlow = MutableStateFlow(ALL_CATEGORY_ID)

    /**
     * 当前选中的分类标识。
     *
     * 顶栏分类行与列表筛选共用同一份状态，两边不会出现选中不一致。
     */
    val selectedCategoryIdFlow: StateFlow<String> = _selectedCategoryIdFlow

    /**
     * 切换分类筛选。
     *
     * @param categoryId 目标分类标识，传 [ALL_CATEGORY_ID] 表示不限分类
     * @author Joker.X
     */
    fun selectCategory(categoryId: String) {
        _selectedCategoryIdFlow.value = categoryId
    }

    private val _categoriesFlow = MutableStateFlow<List<RecordCategory>>(emptyList())

    /** 用户自建分类，不含内置「全部」。 */
    val categoriesFlow: StateFlow<List<RecordCategory>> = _categoriesFlow

    private val _selectedMacroIdFlow = MutableStateFlow<String?>(null)

    /** 当前选中的宏标识。 */
    val selectedMacroIdFlow: StateFlow<String?> = _selectedMacroIdFlow

    private val _serviceEnabledFlow = MutableStateFlow(false)

    /** 录制服务总开关。 */
    val serviceEnabledFlow: StateFlow<Boolean> = _serviceEnabledFlow

    private val _keysVisibleFlow = MutableStateFlow(true)

    /** 悬浮键总开关，仅控制显隐，不改变各宏的启用状态。 */
    val keysVisibleFlow: StateFlow<Boolean> = _keysVisibleFlow

    private val _recordingFlow = MutableStateFlow<RecordRecording?>(null)

    /** 进行中的录制会话，为空表示未在录制。 */
    val recordingFlow: StateFlow<RecordRecording?> = _recordingFlow

    private val _namingFlow = MutableStateFlow<RecordNamingRequest?>(null)

    /** 待命名保存的录制结果。 */
    val namingFlow: StateFlow<RecordNamingRequest?> = _namingFlow

    private val _panelExpandedFlow = MutableStateFlow(false)

    /** 面板是否展开，展开时宏按键窗口让位，避免遮挡面板。 */
    val panelExpandedFlow: StateFlow<Boolean> = _panelExpandedFlow

    /** 当前宏列表快照。 */
    val macros: List<RecordMacro> get() = _macrosFlow.value

    /** 已启用的宏，启用后各出现一个悬浮按键。 */
    val enabledMacros: List<RecordMacro> get() = _macrosFlow.value.filter { it.enabled }

    /** 是否存在已启用的宏。 */
    val hasEnabledMacro: Boolean get() = _macrosFlow.value.any { it.enabled }

    /**
     * 按标识查找宏。
     *
     * @param id 宏标识
     * @return 匹配的宏，未找到时为 null
     * @author Joker.X
     */
    fun macroById(id: String?): RecordMacro? =
        id?.let { key -> _macrosFlow.value.firstOrNull { it.id == key } }

    /**
     * 取分类名称。
     *
     * @param categoryId 分类标识
     * @param fallback 未匹配时使用的回退名称
     * @return 分类名称
     * @author Joker.X
     */
    fun categoryName(categoryId: String, fallback: String): String =
        _categoriesFlow.value.firstOrNull { it.id == categoryId }?.name ?: fallback

    /**
     * 设置面板展开状态。
     *
     * @param expanded 是否展开
     * @author Joker.X
     */
    fun setPanelExpanded(expanded: Boolean) {
        _panelExpandedFlow.value = expanded
    }

    /**
     * 设置录制服务总开关。
     *
     * @param enabled 是否开启
     * @author Joker.X
     */
    fun setServiceEnabled(enabled: Boolean) {
        _serviceEnabledFlow.value = enabled
        appScope.launch { recordMacroRepository.saveServiceEnabled(enabled) }
    }

    /**
     * 设置悬浮键总开关。
     *
     * @param visible 是否显示悬浮键
     * @author Joker.X
     */
    fun setKeysVisible(visible: Boolean) {
        _keysVisibleFlow.value = visible
        appScope.launch { recordMacroRepository.saveKeysVisible(visible) }
    }

    /**
     * 选中一个宏。
     *
     * @param id 宏标识，为空表示取消选中
     * @author Joker.X
     */
    fun selectMacro(id: String?) {
        _selectedMacroIdFlow.value = id
        appScope.launch { recordMacroRepository.saveSelectedMacroId(id) }
    }

    /**
     * 新建分类。
     *
     * @param name 分类名称
     * @return 新建的分类
     * @author Joker.X
     */
    fun addCategory(name: String): RecordCategory {
        val category = RecordCategory(id = UUID.randomUUID().toString(), name = name)
        val next = _categoriesFlow.value + category
        _categoriesFlow.value = next
        appScope.launch { recordMacroRepository.saveCategories(next) }
        return category
    }

    /**
     * 重命名分类。
     *
     * @param id 分类标识
     * @param name 新名称
     * @author Joker.X
     */
    fun renameCategory(id: String, name: String) {
        val next = _categoriesFlow.value.map { if (it.id == id) it.copy(name = name) else it }
        _categoriesFlow.value = next
        appScope.launch { recordMacroRepository.saveCategories(next) }
    }

    /**
     * 删除分类，原属该分类的宏回退到「全部」。
     *
     * @param id 分类标识
     * @author Joker.X
     */
    fun deleteCategory(id: String) {
        // 删除的正是当前筛选时回退到「全部」，避免列表停留在已不存在的分类上。
        if (_selectedCategoryIdFlow.value == id) {
            _selectedCategoryIdFlow.value = ALL_CATEGORY_ID
        }
        _categoriesFlow.value = _categoriesFlow.value.filterNot { it.id == id }
        appScope.launch { recordMacroRepository.saveCategories(_categoriesFlow.value) }
        updateMacros { list ->
            list.map { if (it.categoryId == id) it.copy(categoryId = ALL_CATEGORY_ID) else it }
        }
    }

    /**
     * 修改宏所属分类。
     *
     * @param macroId 宏标识
     * @param categoryId 目标分类标识
     * @author Joker.X
     */
    fun setMacroCategory(macroId: String, categoryId: String) {
        updateMacros { list ->
            list.map { if (it.id == macroId) it.copy(categoryId = categoryId) else it }
        }
    }

    /**
     * 重命名宏。
     *
     * @param macroId 宏标识
     * @param name 新名称
     * @author Joker.X
     */
    fun renameMacro(macroId: String, name: String) {
        updateMacros { list ->
            list.map { if (it.id == macroId) it.copy(name = name) else it }
        }
    }

    /**
     * 替换宏的操作步骤。
     *
     * 步骤编辑（保留末尾几步、删掉前面误操作）只替换步骤列表，
     * 保留名称、分类、回放设置与按键外观，避免用户重新调整外观。
     *
     * @param macroId 宏标识
     * @param steps 新的步骤列表
     * @return 替换后的宏，宏不存在或步骤为空时为 null
     * @author Joker.X
     */
    fun setMacroSteps(macroId: String, steps: List<RecordStep>): RecordMacro? {
        if (steps.isEmpty()) return null
        var updated: RecordMacro? = null
        updateMacros { list ->
            list.map { macro ->
                if (macro.id == macroId) {
                    macro.copy(steps = steps).also { updated = it }
                } else {
                    macro
                }
            }
        }
        return updated
    }

    /**
     * 设置宏的启用状态。
     *
     * @param macroId 宏标识
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun setMacroEnabled(macroId: String, enabled: Boolean) {
        updateMacros { list ->
            list.map { if (it.id == macroId) it.copy(enabled = enabled) else it }
        }
    }

    /**
     * 删除宏，并修正当前选中项。
     *
     * @param macroId 宏标识
     * @author Joker.X
     */
    fun deleteMacro(macroId: String) {
        val next = _macrosFlow.value.filterNot { it.id == macroId }
        _macrosFlow.value = next
        appScope.launch { persistMacros() }
        if (_selectedMacroIdFlow.value == macroId) {
            selectMacro(next.firstOrNull()?.id)
        }
    }

    /**
     * 更新宏的回放设置。
     *
     * @param macroId 宏标识
     * @param playback 新的回放设置
     * @author Joker.X
     */
    fun setPlayback(macroId: String, playback: RecordPlayback) {
        updateMacros { list ->
            list.map { if (it.id == macroId) it.copy(playback = playback) else it }
        }
    }

    /**
     * 更新宏的按键外观。
     *
     * @param macroId 宏标识
     * @param appearance 新的按键外观
     * @author Joker.X
     */
    fun setAppearance(macroId: String, appearance: RecordAppearance) {
        updateMacros { list ->
            list.map { if (it.id == macroId) it.copy(appearance = appearance) else it }
        }
    }

    /**
     * 开始一段新的录制。
     *
     * @author Joker.X
     */
    fun startRecording() {
        _recordingFlow.value = RecordRecording(steps = emptyList())
    }

    /**
     * 追加一个录制操作。
     *
     * 第一个操作确定计时起点，其后每个操作记录距离上一个操作结束的等待时长，
     * 回放时据此还原操作之间的节奏。
     *
     * @param step 操作步骤
     * @param startMillis 操作开始时间戳
     * @param endMillis 操作结束时间戳
     * @author Joker.X
     */
    fun addStep(step: RecordStep, startMillis: Long, endMillis: Long) {
        val current = _recordingFlow.value ?: return
        val delay = if (current.steps.isEmpty()) {
            0L
        } else {
            RecordStepBounds.stepDelay(startMillis - current.lastOperationEndMillis)
        }
        _recordingFlow.value = current.copy(
            steps = current.steps + step.copy(delayMs = delay),
            startedAtMillis = current.startedAtMillis ?: startMillis,
            lastOperationEndMillis = endMillis,
        )
    }

    /**
     * 取当前录制的总时长。
     *
     * @param nowMillis 当前时间戳
     * @return 自第一次操作起的时长，尚未操作时为 0
     * @author Joker.X
     */
    fun recordingElapsedMillis(nowMillis: Long): Long {
        val startedAt = _recordingFlow.value?.startedAtMillis ?: return 0L
        return (nowMillis - startedAt).coerceAtLeast(0L)
    }

    /**
     * 取消录制并丢弃已录内容。
     *
     * @author Joker.X
     */
    fun cancelRecording() {
        _recordingFlow.value = null
    }

    /** 运行条件失效时保留已有步骤供重新连接后命名，禁止自动恢复采集。 */
    fun interruptRecording() {
        val current = _recordingFlow.value ?: return
        if (current.steps.isNotEmpty() && _namingFlow.value == null) {
            _namingFlow.value = RecordNamingRequest(steps = current.steps, suggestedName = AppRuntimeContext.application.getString(R.string.record_interrupted_name))
        }
        _recordingFlow.value = null
    }

    /**
     * 重录，清空已录内容后重新计时。
     *
     * @author Joker.X
     */
    fun restartRecording() {
        _recordingFlow.value = RecordRecording(steps = emptyList())
    }

    /**
     * 请求保存，进入命名环节。
     *
     * @param suggestedName 建议名称
     * @author Joker.X
     */
    fun requestSave(suggestedName: String) {
        val current = _recordingFlow.value ?: return
        _namingFlow.value = RecordNamingRequest(steps = current.steps, suggestedName = suggestedName)
    }

    /**
     * 直接用给定步骤新增一个宏（供 AI 操作转录制调用，不经过录制命名流程）。
     *
     * @param steps 操作步骤
     * @param name 宏名称
     * @param categoryId 所属分类标识
     * @return 新建的宏，步骤为空时为 null
     * @author Joker.X
     */
    fun addMacro(steps: List<RecordStep>, name: String, categoryId: String = ALL_CATEGORY_ID): RecordMacro? {
        if (steps.isEmpty()) return null
        val macro = RecordMacro(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "AI 录制" },
            categoryId = categoryId,
            enabled = false,
            steps = steps,
        )
        val next = _macrosFlow.value + macro
        _macrosFlow.value = next
        appScope.launch { persistMacros() }
        selectMacro(macro.id)
        return macro
    }

    /**
     * 导入市场方案为本地宏。
     *
     * 以市场方案 ID 关联本地宏：同一方案重复导入时保留本地标识、分类与回放配置，只覆盖名称、步骤与来源；
     * 首次导入创建新的本地宏，默认不启用，需要用户手动开启才会出现悬浮按键。
     *
     * @param name 方案名称
     * @param steps 操作步骤
     * @param source 市场来源信息
     * @return 是否覆盖了已有宏
     * @author Joker.X
     */
    fun importMacro(name: String, steps: List<RecordStep>, source: RecordMacroSource): Boolean {
        val existing = _macrosFlow.value
        val index = existing.indexOfFirst { it.source?.planId == source.planId }
        val next = if (index >= 0) {
            val current = existing[index]
            existing.toMutableList().apply {
                this[index] = current.copy(
                    name = name.ifBlank { current.name },
                    steps = steps,
                    enabled = false,
                    source = source,
                )
            }
        } else {
            existing + RecordMacro(
                id = UUID.randomUUID().toString(),
                name = name.ifBlank { AppSnackbar.resolveString(RecordRes.string.record_update_fallback_name) },
                categoryId = ALL_CATEGORY_ID,
                enabled = false,
                steps = steps,
                source = source,
            )
        }
        _macrosFlow.value = next
        appScope.launch { persistMacros() }
        return index >= 0
    }

    /**
     * 写入宏的市场来源。
     *
     * 分享到市场成功后由发布流程回写，宏不存在时忽略，不影响发布结果。
     *
     * @param macroId 宏标识
     * @param source 市场来源信息
     * @author Joker.X
     */
    fun setMacroSource(macroId: String, source: RecordMacroSource) {
        updateMacros { list ->
            list.map { if (it.id == macroId) it.copy(source = source) else it }
        }
    }

    /**
     * 应用市场方案的新版本步骤。
     *
     * 只替换步骤与来源版本，保留本地标识、名称、分类、启用状态、回放设置与按键外观；
     * 宏已被删除或来源缺失时不写入。
     *
     * @param macroId 宏标识
     * @param steps 远程操作步骤
     * @param version 远程方案版本号
     * @return 是否写入成功
     * @author Joker.X
     */
    fun applyMarketUpdate(macroId: String, steps: List<RecordStep>, version: Int): Boolean {
        val existing = _macrosFlow.value
        val index = existing.indexOfFirst { it.id == macroId }
        if (index < 0) return false
        val current = existing[index]
        val source = current.source ?: return false
        val next = existing.toMutableList().apply {
            this[index] = current.copy(
                steps = steps,
                source = source.copy(version = version, updatedAt = System.currentTimeMillis()),
            )
        }
        _macrosFlow.value = next
        appScope.launch { persistMacros() }
        return true
    }

    /**
     * 取消命名，连同录制内容一并丢弃。
     *
     * @author Joker.X
     */
    fun cancelNaming() {
        _namingFlow.value = null
        _recordingFlow.value = null
    }

    /**
     * 确认命名，创建宏并结束录制。
     *
     * 新建的宏默认未启用，需在面板或首页手动开启后才会出现悬浮按键。
     *
     * @param name 宏名称
     * @param categoryId 所属分类标识
     * @author Joker.X
     */
    fun confirmNaming(name: String, categoryId: String) {
        val request = _namingFlow.value ?: return
        val macro = RecordMacro(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { request.suggestedName },
            categoryId = categoryId,
            enabled = false,
            steps = request.steps,
        )
        val next = _macrosFlow.value + macro
        _macrosFlow.value = next
        appScope.launch { persistMacros() }
        selectMacro(macro.id)
        _namingFlow.value = null
        _recordingFlow.value = null
    }

    /**
     * 生成新宏的建议名称序号。
     *
     * @return 当前宏数量加一
     * @author Joker.X
     */
    fun nextMacroIndex(): Int = _macrosFlow.value.size + 1

    /**
     * 更新宏列表并持久化。
     *
     * @param transform 列表变换
     * @author Joker.X
     */
    private fun updateMacros(transform: (List<RecordMacro>) -> List<RecordMacro>) {
        val next = transform(_macrosFlow.value)
        _macrosFlow.value = next
        appScope.launch { persistMacros() }
    }
}