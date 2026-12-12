package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.impl.model.AiSkillItem
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillOrigin

/**
 * 技能页面的静态预览数据。
 *
 * 预览只表达列表形态与状态差异，不读取技能目录、不发起网络请求；数据同时覆盖内置技能
 * 与安装技能、启用与关闭两种外观。
 *
 * @author Joker.X
 */
internal object AiSkillPreviewData {

    /** 内置技能示例。 */
    val builtin: AiSkillItem = AiSkillItem(
        id = "convert-rule",
        name = "convert-rule",
        display = "保存为规则",
        description = "把刚做过的一遍操作保存成自动执行的规则",
        examples = listOf("转换为规则", "存成规则"),
        origin = SkillOrigin.BUILTIN,
        enabled = true,
        removable = false,
        resourceCount = 3,
    )

    /** 安装技能示例，同时用于展示关闭状态。 */
    val installed: AiSkillItem = AiSkillItem(
        id = "pdf-toolkit",
        name = "pdf-toolkit",
        display = "PDF 工具箱",
        description = "整理、拆分与合并本地 PDF 文件",
        examples = listOf("把这个 PDF 拆成单页"),
        origin = SkillOrigin.INSTALLED,
        enabled = false,
        removable = true,
        resourceCount = 12,
    )

    /** 列表预览数据。 */
    val skills: List<AiSkillItem> = listOf(installed, builtin)
}
