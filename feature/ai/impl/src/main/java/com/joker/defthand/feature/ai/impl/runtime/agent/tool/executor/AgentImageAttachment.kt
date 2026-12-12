package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.ModelImage

/**
 * 图片附件读取结果。
 *
 * 失败按可处置方式区分：体积超限可以压缩后重试，格式不支持应改用其它方式，未授权需要用户重新选择或授权，
 * 不可读表示来源当前不存在。执行器把每种结果映射为独立原因码。
 *
 * @author Joker.X
 */
internal sealed interface AgentImageAttachment {

    /**
     * 读取成功，图片已编码为模型可消费的数据 URL。
     *
     * @param image 模型图片引用
     * @author Joker.X
     */
    data class Attached(val image: ModelImage) : AgentImageAttachment

    /** 图片体积超过视觉附件上限。 */
    object TooLarge : AgentImageAttachment

    /** 文件不是可识别的图片。 */
    object Unsupported : AgentImageAttachment

    /** 来源当前不可读。 */
    object Unavailable : AgentImageAttachment

    /** 读取未获授权。 */
    object AccessDenied : AgentImageAttachment
}

/**
 * 图片附件通道。
 *
 * 把用户指定的一张图片读取、降采样并编码为模型视觉输入。实现负责来源访问与体积控制，
 * 调用方只处理结构化结果；路径与内容不写入日志。
 *
 * @author Joker.X
 */
internal interface AgentImageAttachmentSource {

    /**
     * 读取一张图片。
     *
     * @param reference 文件系统绝对路径或已授权的 content URI
     * @return 读取结果
     * @author Joker.X
     */
    suspend fun read(reference: String): AgentImageAttachment
}
