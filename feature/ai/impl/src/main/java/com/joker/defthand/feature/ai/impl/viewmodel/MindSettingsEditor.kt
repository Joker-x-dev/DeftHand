package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityRequest
import com.joker.defthand.core.permission.PermissionGate
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.impl.R
import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.impl.model.MindDraft
import com.joker.defthand.feature.ai.impl.runtime.chat.MindSettings
import com.joker.defthand.feature.ai.impl.runtime.chat.MindSettingsRepository
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 展示草稿并绑定确认事件，弹层由页面宿主提供。 */
internal typealias MindSettingsPresenter = (MindDraft, (MindDraft) -> Unit) -> Unit

/**
 * 协调感知设置加载、系统授权和持久化，页面销毁时停止回调。
 * @param scope 页面生命周期
 * @param repository 感知设置仓库
 * @param tools 工具偏好及写入队列
 */
internal class MindSettingsEditor(
    private val scope: CoroutineScope,
    private val repository: MindSettingsRepository,
    private val tools: AiToolCatalogState,
) {
    /** 串行执行加载、授权及提交。 */
    private var busy = false

    /** @param show 显示设置表单 */
    fun open(show: MindSettingsPresenter) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (tools.load().isFailure) {
                    AppSnackbar.show(resId = R.string.ai_memory_load_failed)
                    return@launch
                }
                val current = repository.settings.value
                val draft = MindDraft(
                    current,
                    tools.isEnabled(BuiltinTool.MEMORY_GET.id),
                    current.excluded.sorted().joinToString("\n"),
                )
                present(draft, show)
            } finally {
                busy = false
            }
        }
    }

    /**
     * @param draft 初值或上一次未提交成功的草稿
     * @param show 弹层入口
     */
    private fun present(draft: MindDraft, show: MindSettingsPresenter) {
        show(draft) { edited ->
            if (!busy) {
                busy = true
                val required = edited.requiredPermissions(
                    repository.settings.value,
                    tools.isEnabled(BuiltinTool.MEMORY_GET.id),
                )
                if (required.isEmpty()) finish(edited, true, show)
                else PermissionGate.ensure(CapabilityRequest.all(required)) { finish(edited, it, show) }
            }
        }
    }

    /**
     * @param draft 用户确认的输入
     * @param granted 授权是否通过
     * @param show 失败时恢复草稿
     */
    private fun finish(draft: MindDraft, granted: Boolean, show: MindSettingsPresenter) {
        scope.launch {
            try {
                if (!granted) {
                    present(draft, show)
                } else if (!save(draft)) {
                    AppSnackbar.show(resId = R.string.mind_failed)
                    present(draft, show)
                }
            } finally {
                busy = false
            }
        }
    }

    /**
     * 重试以实际持久化状态为基准，避免重复调度或覆盖后台进度。
     * @param draft 确认时的偏好
     * @return 所有变更是否成功保存
     */
    private suspend fun save(draft: MindDraft): Boolean {
        val names = MindSettings.packages(draft.packages) ?: return false
        val id = BuiltinTool.MEMORY_GET.id
        val next = draft.settings
        // 禁用优先落盘，开启读取则等待感知偏好保存成功。
        if (!draft.memory && tools.isEnabled(id) && !tools.saveToolEnabled(id, false)) return false
        val saved = withContext(Dispatchers.IO) {
            val current = repository.settings.value
            val unchanged = current.enabled == next.enabled && current.sources == next.sources &&
                current.notify == next.notify && current.excluded == names
            unchanged || repository.update {
                it.copy(enabled = next.enabled, sources = next.sources, notify = next.notify, excluded = names)
            }
        }
        return saved && (!draft.memory || tools.isEnabled(id) || tools.saveToolEnabled(id, true))
    }
}
