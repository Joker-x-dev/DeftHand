package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeKind
import java.util.Locale
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry

/**
 * 作用域条目标题。
 *
 * 全局作用域使用固定名称，会话与命名空间作用域拼接各自标识。
 *
 * @param kind 作用域分组
 * @param label 作用域名称
 * @return 展示文本
 * @author Joker.X
 */
@Composable
internal fun memoryScopeTitle(kind: AiMemoryScopeKind, label: String): String = when (kind) {
    AiMemoryScopeKind.GLOBAL -> stringResource(AiImplRes.string.ai_memory_scope_global)
    AiMemoryScopeKind.PERSONAL -> stringResource(
        if (label == "focus") AiImplRes.string.ai_mind_focus else AiImplRes.string.ai_mind_rapport,
    )
    AiMemoryScopeKind.BRIEF -> label
    AiMemoryScopeKind.SESSION -> stringResource(AiImplRes.string.ai_memory_scope_session, label)
    AiMemoryScopeKind.NAMESPACE -> stringResource(AiImplRes.string.ai_memory_scope_namespace, label)
}

/**
 * 作用域分组标题。
 *
 * @param kind 作用域分组
 * @return 展示文本
 * @author Joker.X
 */
@Composable
internal fun memoryGroupTitle(kind: AiMemoryScopeKind): String = when (kind) {
    AiMemoryScopeKind.GLOBAL -> stringResource(AiImplRes.string.ai_memory_group_global)
    AiMemoryScopeKind.PERSONAL -> stringResource(AiImplRes.string.ai_mind_personal)
    AiMemoryScopeKind.BRIEF -> stringResource(AiImplRes.string.ai_mind_briefs)
    AiMemoryScopeKind.SESSION -> stringResource(AiImplRes.string.ai_memory_group_session)
    AiMemoryScopeKind.NAMESPACE -> stringResource(AiImplRes.string.ai_memory_group_namespace)
}

/**
 * 记忆用量文本。
 *
 * 与记忆文档的呈现一致：小于 1 KiB 按字节展示，之后按 KiB 与 MiB 保留小数。
 *
 * @param bytes 字节数
 * @return 便于阅读的用量文本
 * @author Joker.X
 */
internal fun formatMemoryBytes(bytes: Int): String = when {
    bytes < 1_024 -> bytes.toString() + " B"
    bytes < 1_024 * 1_024 -> "%.1f KiB".format(Locale.ROOT, bytes / 1_024.toDouble())
    bytes % (1_024 * 1_024) == 0 -> (bytes / (1_024 * 1_024)).toString() + " MiB"
    else -> "%.2f MiB".format(Locale.ROOT, bytes / (1_024 * 1_024).toDouble())
}
