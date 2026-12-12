package com.joker.defthand.feature.ai.impl.runtime.local

import com.google.ai.edge.litertlm.OpenApiTool

/**
 * 由工具目录 Schema 生成的端侧原生工具。
 *
 * 端侧直接把已启用工具的 OpenAI function Schema 交给 LiteRT-LM，由引擎负责声明与解析，
 * 不再通过 run_tool 文本入口转发，也不需要为单个工具写提示或别名。
 *
 * @param descriptionJson 工具 Schema JSON
 * @author Joker.X
 */
class LocalOpenApiTool(
    private val descriptionJson: String,
) : OpenApiTool {

    /**
     * 返回工具描述 JSON。
     *
     * @return 工具 Schema
     * @author Joker.X
     */
    override fun getToolDescriptionJsonString(): String = descriptionJson

    /**
     * 手动工具调用模式由 Agent 主循环执行，引擎不会调用此方法。
     *
     * @param input 模型参数
     * @return 空结果
     * @author Joker.X
     */
    override fun execute(input: String): String = ""
}
