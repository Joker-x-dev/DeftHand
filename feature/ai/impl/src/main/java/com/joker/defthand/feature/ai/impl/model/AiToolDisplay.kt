package com.joker.defthand.feature.ai.impl.model

import androidx.annotation.DrawableRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 按内置工具类型解析展示信息，元工具沿用过程标签，外部工具保留注册名。
 */
internal object AiToolDisplay {
    /**
     * 内置工具使用独立中文说明，扩展工具沿用发布者的描述。
     * @param tool 工具设置项
     * @return 用户可读的用途摘要
     */
    fun summary(tool: AiToolItem): String = BuiltinTool.byId[tool.name]?.summary ?: ModelToolGroup.byId[tool.name]?.summary ?: tool.description

    /** 通用兜底图标。 */
    private val fallbackIcon: Int = AiImplRes.drawable.ic_tabler_tool

    /**
     * 查询工具中文显示名。
     *
     * @param toolId 工具 ID
     * @return 中文显示名，未登记时回落工具 ID
     * @author Joker.X
     */
    fun name(toolId: String): String = BuiltinTool.byId[toolId]?.title ?: ModelToolGroup.byId[toolId]?.title ?: AiTraceLabels.ACTION_LABELS[toolId] ?: toolId

    /**
     * 查询工具图标资源。
     *
     * @param toolId 工具 ID
     * @return 图标资源，未登记时回落通用工具图标
     * @author Joker.X
     */
    @DrawableRes
    fun icon(toolId: String): Int = BuiltinTool.byId[toolId]?.icon ?: ModelToolGroup.byId[toolId]?.actions?.first()?.icon ?: fallbackIcon

    /**
     * 判断工具是否有中文显示名。
     *
     * @param toolId 工具 ID
     * @return 已登记时为 true
     * @author Joker.X
     */
    fun hasName(toolId: String): Boolean = toolId in BuiltinTool.byId

    /**
     * 判断工具是否有专属图标。
     *
     * @param toolId 工具 ID
     * @return 已登记专属图标时为 true
     * @author Joker.X
     */
    fun hasIcon(toolId: String): Boolean = toolId in BuiltinTool.byId

    /** 已登记显示名的工具 ID 集合。 */
    fun nameToolIds(): Set<String> = BuiltinTool.byId.keys

    /** 已登记专属图标的工具 ID 集合。 */
    fun iconToolIds(): Set<String> = BuiltinTool.byId.keys
}