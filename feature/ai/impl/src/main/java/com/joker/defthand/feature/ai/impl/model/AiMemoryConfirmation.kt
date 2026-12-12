package com.joker.defthand.feature.ai.impl.model

/**
 * 待确认的记忆删除操作。
 *
 * 删除属于不可撤销操作，页面在真正写入前先展示确认对话框；确认动作由 ViewModel 在
 * 用户确认后执行，取消时直接丢弃待确认项。
 *
 * @author Joker.X
 */
internal sealed interface AiMemoryConfirmation {

    /** 清空全部作用域的记忆。 */
    data object ClearAll : AiMemoryConfirmation

    /**
     * 删除单个作用域的记忆。
     *
     * @param storageKey 作用域标识
     * @param kind 作用域分组
     * @param label 作用域名称
     * @author Joker.X
     */
    data class DeleteScope(
        val storageKey: String,
        val kind: AiMemoryScopeKind,
        val label: String,
    ) : AiMemoryConfirmation
}
