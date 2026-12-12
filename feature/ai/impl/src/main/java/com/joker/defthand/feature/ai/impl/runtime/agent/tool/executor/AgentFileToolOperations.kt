package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.JsonObject

/**
 * 文件工具操作层。
 *
 * 对外提供读文件、写文件、精确替换、元信息查询与目录列举的统一入口：所有路径先经 [AgentFileSandbox] 解析，
 * 所有内容读取都有字节上限并按块解码，覆盖写入通过同目录暂存文件原子替换。方法返回结果字段而不是完整载荷，
 * 由执行器统一附加成功标记；失败以 [AgentFileToolException] 抛出，由 [AgentFileToolFailures] 收敛为原因码。
 *
 * 具体实现按职责分布在 [AgentFileReadOperations]、[AgentFileWriteOperations]、[AgentFileEditOperations]
 * 与 [AgentFileDirectoryOperations]，本类只做参数转发，保持对外调用面不变。
 *
 * 文本上限沿用工具 Schema：单次读取最多 16000 字节，精确替换与写入最多 512 KiB，
 * 列表输出不超过 16000 字符。文件内容不写入日志。
 *
 * @param sandbox 文件访问沙箱
 * @param textReader 有界文本读取器
 * @author Joker.X
 */
internal class AgentFileToolOperations(
    private val sandbox: AgentFileSandbox,
    private val textReader: AgentFileTextReader = AgentFileTextReader(),
) {

    /** 读取与元信息操作。 */
    private val readOperations: AgentFileReadOperations = AgentFileReadOperations(sandbox, textReader)

    /** 写入操作。 */
    private val writeOperations: AgentFileWriteOperations = AgentFileWriteOperations(sandbox)

    /** 精确替换操作。 */
    private val editOperations: AgentFileEditOperations = AgentFileEditOperations(sandbox)

    /** 目录列举操作。 */
    private val directoryOperations: AgentFileDirectoryOperations = AgentFileDirectoryOperations(sandbox)

    /**
     * 查询文件或目录元信息。
     *
     * @param path 目标路径
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun statFile(
        path: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject = readOperations.statFile(path, environment, identity, cwd)

    /**
     * 读取一段 UTF-8 文本。
     *
     * 按字节窗口读取并支持按行定位：start_line 只在 offset_bytes 为 0 时生效，
     * 返回的 next_offset_bytes 是准确续读位置。二进制内容、非法 UTF-8 与超限文件分别拒绝，
     * 不把整份文件载入内存。
     *
     * @param path 目标路径
     * @param offsetBytes 起始字节位置
     * @param maxBytes 字节预算
     * @param startLine 起始行号，空值表示按字节读取
     * @param maxLines 行数上限
     * @param expectedRevision 期望版本
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun readFile(
        path: String?,
        offsetBytes: Long,
        maxBytes: Int,
        startLine: Int?,
        maxLines: Int,
        expectedRevision: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject = readOperations.readFile(
        path = path,
        offsetBytes = offsetBytes,
        maxBytes = maxBytes,
        startLine = startLine,
        maxLines = maxLines,
        expectedRevision = expectedRevision,
        environment = environment,
        identity = identity,
        cwd = cwd,
    )

    /**
     * 创建、覆盖或追加 UTF-8 文件。
     *
     * 覆盖写入通过同目录暂存文件加原子替换完成，atomic=false 表示文件系统不支持原子替换，
     * 已降级为普通替换；追加写入直接追加到文件尾部。目标父目录不存在时在沙箱内创建。
     *
     * @param path 目标路径
     * @param content 文件内容或追加内容
     * @param append 是否追加
     * @param expectedRevision 期望版本
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun writeFile(
        path: String?,
        content: String,
        append: Boolean,
        expectedRevision: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject = writeOperations.writeFile(
        path = path,
        content = content,
        append = append,
        expectedRevision = expectedRevision,
        environment = environment,
        identity = identity,
        cwd = cwd,
    )

    /**
     * 在文件中精确替换文本。
     *
     * 默认要求 old_text 唯一匹配：未命中与多处匹配都不写入，并回报命中数量；
     * replace_all=true 时替换全部命中。写入前以读取版本的摘要复核文件未被外部改动，
     * 避免覆盖并发修改。
     *
     * @param path 目标路径
     * @param oldText 旧文本
     * @param newText 新文本
     * @param replaceAll 是否替换全部命中
     * @param expectedRevision 期望版本
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun editFile(
        path: String?,
        oldText: String,
        newText: String,
        replaceAll: Boolean,
        expectedRevision: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject = editOperations.editFile(
        path = path,
        oldText = oldText,
        newText = newText,
        replaceAll = replaceAll,
        expectedRevision = expectedRevision,
        environment = environment,
        identity = identity,
        cwd = cwd,
    )

    /**
     * 分页列举目录直接子项。
     *
     * 条目按名称排序后从 offset 开始取页，隐藏项在取页后过滤；next_offset 是稳定的原始枚举位置，
     * 续页保持同一路径与 expected_revision。目录在枚举期间变化时游标失效。
     *
     * @param path 目录路径，空值表示工作目录
     * @param showHidden 是否列出隐藏项
     * @param limit 单页条目数
     * @param offset 原始枚举位置
     * @param expectedRevision 期望目录版本
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun listDirectory(
        path: String?,
        showHidden: Boolean,
        limit: Int,
        offset: Int,
        expectedRevision: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject = directoryOperations.listDirectory(
        path = path,
        showHidden = showHidden,
        limit = limit,
        offset = offset,
        expectedRevision = expectedRevision,
        environment = environment,
        identity = identity,
        cwd = cwd,
    )
}
