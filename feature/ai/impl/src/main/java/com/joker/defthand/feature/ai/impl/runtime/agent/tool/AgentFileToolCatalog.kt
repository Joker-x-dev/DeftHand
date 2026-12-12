package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文件工具目录。
 *
 * 声明文本读取、写入、精确替换、元信息查询、目录列举与内容检索工具的 Schema。参数名、必填项、
 * 取值范围与默认值取自 Eta 同名工具，模型侧调用契约保持一致。
 *
 * 文件工具属于终端环境的一部分，分组开关 [AgentToolCatalogOptions.terminalTools] 关闭时整个分区不参与发布。
 * 执行侧依赖文件沙箱与路径解析运行时；该运行时尚未随本分区交付，目录只声明调用契约。
 *
 * @author Joker.X
 */
internal class AgentFileToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.FILE

    /**
     * 列出文件工具条目。
     *
     * @param options 目录开关，关闭终端分组时返回空列表
     * @param capabilities 当前设备能力快照，文件工具不按其收窄
     * @return 文件工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.terminalTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = "read_file",
                description = DESCRIPTION_READ_FILE,
                properties = environmentProperties() + linkedMapOf(
                    "path" to AgentToolSchema.path(),
                    "offset_bytes" to AgentToolSchemaExtensions.integer(
                        "字节起点，默认 0；续读使用上次 next_offset_bytes，不要自行推算。",
                        minimum = 0,
                    ),
                    "max_bytes" to AgentToolSchemaExtensions.integer(
                        "单次文本字节预算，默认 16000；为兼容旧调用接受更大值，但实际最多返回 16000 字节。",
                        minimum = 4,
                        maximum = 262_144,
                    ),
                    "start_line" to AgentToolSchemaExtensions.integer(
                        "可选的 1 起始行号，按行读取时 offset_bytes 应省略或为 0；远距离定位受扫描预算限制，检查 start_line_reached。",
                        minimum = 1,
                    ),
                    "max_lines" to AgentToolSchemaExtensions.integer(
                        "最多返回多少行，默认 200；超长单行也受字节预算限制。",
                        minimum = 1,
                        maximum = 2_000,
                    ),
                    "expected_revision" to AgentToolSchema.revision(),
                ),
                required = listOf("path"),
            ),
            agentToolDescriptor(
                name = "write_file",
                description = DESCRIPTION_WRITE_FILE,
                properties = environmentProperties() + linkedMapOf(
                    "path" to AgentToolSchema.path(),
                    "content" to AgentToolSchemaExtensions.text(
                        "完整文件内容或追加内容，UTF-8 编码后最多 512 KiB。",
                        maxLength = 524_288,
                    ),
                    "append" to AgentToolSchemaExtensions.boolean(
                        "是否在文件尾部追加，默认 false。",
                        default = false,
                    ),
                    "expected_revision" to AgentToolSchema.revision(),
                ),
                required = listOf("path", "content"),
            ),
            agentToolDescriptor(
                name = "edit_file",
                description = DESCRIPTION_EDIT_FILE,
                properties = environmentProperties() + linkedMapOf(
                    "path" to AgentToolSchema.path(),
                    "old_text" to AgentToolSchemaExtensions.text(
                        "必须与文件中旧内容完全匹配，不可为空。",
                        maxLength = 524_288,
                        minLength = 1,
                    ),
                    "new_text" to AgentToolSchemaExtensions.text(
                        "替换内容，空字符串表示删除匹配片段。",
                        maxLength = 524_288,
                    ),
                    "replace_all" to AgentToolSchemaExtensions.boolean(
                        "是否替换全部匹配，默认 false。",
                        default = false,
                    ),
                    "expected_revision" to AgentToolSchema.revision(),
                ),
                required = listOf("path", "old_text", "new_text"),
            ),
            agentToolDescriptor(
                name = "stat_file",
                description = "查询已知文件或目录的规范路径、类型、大小及版本，不读取正文。",
                properties = environmentProperties() + linkedMapOf(
                    "path" to AgentToolSchema.path(),
                ),
                required = listOf("path"),
            ),
            agentToolDescriptor(
                name = "list_directory",
                description = DESCRIPTION_LIST_DIRECTORY,
                properties = environmentProperties() + linkedMapOf(
                    "path" to AgentToolSchema.path(),
                    "show_hidden" to AgentToolSchemaExtensions.boolean(
                        "是否列出隐藏项，默认 false。",
                        default = false,
                    ),
                    "limit" to AgentToolSchemaExtensions.integer(
                        "原始目录单页条目数，默认 80，隐藏项过滤后可能不足此数。",
                        minimum = 1,
                        maximum = 200,
                    ),
                    "offset" to AgentToolSchemaExtensions.integer(
                        "目录枚举位置，默认 0；续页使用 next_offset。",
                        minimum = 0,
                    ),
                    "expected_revision" to AgentToolSchema.revision(),
                ),
            ),
            agentToolDescriptor(
                name = "glob_files",
                description = DESCRIPTION_GLOB_FILES,
                properties = environmentProperties() + linkedMapOf(
                    "path" to AgentToolSchema.path(),
                    "pattern" to AgentToolSchemaExtensions.text(
                        "相对于搜索目录的模式，例如 **/*.json。",
                        maxLength = 500,
                        minLength = 1,
                    ),
                    "limit" to AgentToolSchemaExtensions.integer(
                        "最多返回条目数，默认 80。",
                        minimum = 1,
                        maximum = 200,
                    ),
                    "cursor" to AgentToolSchemaExtensions.text(
                        "上次查询返回的不透明续查游标，保持所有查询条件不变。",
                        maxLength = MAX_CURSOR_CHARS,
                    ),
                    "include_hidden" to AgentToolSchemaExtensions.boolean(
                        "是否包含隐藏项，默认 false。",
                        default = false,
                    ),
                ),
                required = listOf("pattern"),
            ),
            agentToolDescriptor(
                name = "grep_files",
                description = DESCRIPTION_GREP_FILES,
                properties = environmentProperties() + linkedMapOf(
                    "path" to AgentToolSchema.path(),
                    "query" to AgentToolSchemaExtensions.text(
                        "要查找的字面文本，不是正则表达式。",
                        maxLength = 500,
                        minLength = 1,
                    ),
                    "glob" to AgentToolSchemaExtensions.text(
                        "相对于目录的文件模式，默认 **/*。",
                        maxLength = 500,
                    ),
                    "limit" to AgentToolSchemaExtensions.integer(
                        "最多返回匹配条数，默认 50。",
                        minimum = 1,
                        maximum = 200,
                    ),
                    "cursor" to AgentToolSchemaExtensions.text(
                        "上次查询返回的续查游标，保持所有查询条件不变。",
                        maxLength = MAX_CURSOR_CHARS,
                    ),
                    "case_sensitive" to AgentToolSchemaExtensions.boolean(
                        "是否区分大小写，默认 true。",
                        default = true,
                    ),
                    "include_hidden" to AgentToolSchemaExtensions.boolean(
                        "是否包含隐藏项，默认 false。",
                        default = false,
                    ),
                ),
                required = listOf("query"),
            ),
        )
    }

    /**
     * 构造文件工具共用的环境参数。
     *
     * @return 环境、身份与工作目录参数声明
     * @author Joker.X
     */
    private fun environmentProperties(): Map<String, JsonObject> = linkedMapOf(
        "environment" to AgentToolSchema.enumString(
            "文件路径所属环境（默认 android）：读写或搜索 Linux 环境内的路径（如 /workspace、/workspace/mounts/<name>、/root）时必须显式传 linux；" +
                "使用 Android 宿主路径时传 android。不能使用宿主 rootfs 路径代替 guest 路径。",
            "android",
            "linux",
        ),
        "identity" to AgentToolSchema.enumString(
            "可选的宿主执行身份；Android 已确认 Root 授权时默认 root，否则 user，与终端一致。" +
                "Linux 按所选后端解析，PRoot 使用 user，chroot 使用 root。",
            "user",
            "root",
        ),
        "cwd" to AgentToolSchemaExtensions.text(
            "可选的工作目录；省略时与终端共用当前环境的默认工作区，实际路径见本次执行上下文。",
            maxLength = 4_096,
        ),
    )

    /** 文件工具面向模型的用途说明与游标长度上限。 */
    private companion object {

        /** 搜索游标最大长度。 */
        const val MAX_CURSOR_CHARS = 16_384

        /** 读取文本。 */
        const val DESCRIPTION_READ_FILE =
            "读取 UTF-8 文本。已知路径直接读取；返回的 next_offset_bytes 是准确续读位置，续读同时传 expected_revision。" +
                "支持 start_line 定位；超长行可分段，二进制请使用对应媒体工具。"

        /** 写入文本。 */
        const val DESCRIPTION_WRITE_FILE =
            "创建、完整覆盖或追加 UTF-8 文件；会创建父目录。局部修改请用 edit_file。" +
                "expected_revision 可防止覆盖已变化的文件；atomic 说明后端是否原子替换。"

        /** 精确替换。 */
        const val DESCRIPTION_EDIT_FILE =
            "精确替换不超过 512 KiB 的 UTF-8 文件中的 old_text。默认必须唯一匹配；未找到或多处匹配时不写入，" +
                "应重新读取或补充上下文。写入前再次检查旧内容；atomic 不代表与外部程序互斥。"

        /** 列举目录。 */
        const val DESCRIPTION_LIST_DIRECTORY =
            "分页列出直接子项，返回结构化条目与 next_offset。下一页使用相同路径、next_offset 和 expected_revision；" +
                "has_more=false 才表示列举完成。"

        /** 按模式查找文件。 */
        const val DESCRIPTION_GLOB_FILES =
            "按路径模式递归查找工作目录内的文件。支持 *、?、**，默认跳过隐藏目录且不追踪目录链接。" +
                "结果有界；继续查询使用原样 cursor，partial=true 时不能断言已搜索全部文件。"

        /** 检索文件内容。 */
        const val DESCRIPTION_GREP_FILES =
            "在工作目录的 UTF-8 文本中搜索字面文本，返回路径、行号与匹配行。默认区分大小写；不依赖系统 rg。" +
                "按条目和字节预算分段扫描，可通过游标续查；二进制和不可访问项会被跳过并报告不完整范围。"
    }
}
