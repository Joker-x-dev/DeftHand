package com.joker.defthand.feature.ai.impl.runtime.skill
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能文件解析器。
 *
 * 只解析扁平键值：数组写成 `["a", "b"]`，单值取冒号后整行。缺少元数据时返回 null，
 * 避免一个写坏的技能文件影响其它技能装载。解析器不接触文件系统与来源信息，
 * 来源、启用状态由仓库在装载后补齐。
 *
 * @author Joker.X
 */
object SkillParser {

    /**
     * 解析技能文件。
     *
     * @param id 技能标识（目录名）
     * @param text 文件全文
     * @return 技能，缺少名称或没有正文时为 null
     * @author Joker.X
     */
    fun parse(id: String, text: String): Skill? {
        val normalized = text.replace("\r\n", "\n")
        val start = normalized.indexOf(FENCE)
        if (start < 0) return null
        val end = normalized.indexOf("\n" + FENCE, start + FENCE.length)
        if (end < 0) return null
        val header = normalized.substring(start + FENCE.length, end)
        val body = normalized.substring(end + FENCE.length + 1)
        val meta = HashMap<String, String>()
        header.lineSequence().forEach { line ->
            val separator = line.indexOf(':')
            if (separator <= 0) return@forEach
            meta[line.substring(0, separator).trim()] = line.substring(separator + 1).trim()
        }
        val name = meta["name"]?.ifBlank { null } ?: return null
        if (body.isBlank()) return null
        return Skill(
            id = id,
            name = name,
            display = meta["display"].orEmpty().ifBlank { name },
            description = meta["description"].orEmpty(),
            examples = parseList(meta["examples"]),
            handler = meta["handler"]?.ifBlank { null },
            body = body.trim(),
        )
    }

    /**
     * 解析数组值。
     *
     * 支持 `["a", "b"]` 与 `a, b` 两种写法，元素去引号去空格。
     *
     * @param raw 原始值
     * @return 元素列表
     * @author Joker.X
     */
    private fun parseList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.trim()
            .removePrefix("[")
            .removeSuffix("]")
            .split(',')
            .map { it.trim().trim('"', '\'') }
            .filter { it.isNotEmpty() }
    }

    /** 元数据围栏。 */
    private const val FENCE = "---"
}
