package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 输入栏待补充附件通道。
 *
 * 生图卡片把要继续编辑的生成图片投递到本通道，输入栏收集后追加为图片附件并清空通道。
 *
 * @author Joker.X
 */
internal object AiComposerPendingAttachments {
    private val _pending = MutableStateFlow<List<AiComposerAttachment>>(emptyList())

    /** 待输入栏收集的附件。 */
    val pending: StateFlow<List<AiComposerAttachment>> = _pending.asStateFlow()

    /**
     * 投递一个待发送附件。
     *
     * @param attachment 图片附件
     * @author Joker.X
     */
    fun post(attachment: AiComposerAttachment) {
        _pending.update { list -> list + attachment }
    }

    /** 清空已收集的附件。 */
    fun clear() {
        _pending.value = emptyList()
    }
}
