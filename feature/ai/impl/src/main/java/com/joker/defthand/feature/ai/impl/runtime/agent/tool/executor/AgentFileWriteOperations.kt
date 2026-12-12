package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileAtomicWriter.writeBytes
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.WRITE_MODE_APPEND
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.WRITE_MODE_OVERWRITE
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.encodeContent
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.statOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 文件写入操作。
 *
 * 承担 write_file：创建、覆盖或追加 UTF-8 文件。覆盖写入委托原子写入器经同目录暂存文件替换，
 * 追加写入直接写入文件尾部；写入前复核期望版本，失败统一以 AgentFileToolException 抛出。
 *
 * @param sandbox 文件访问沙箱
 * @author Joker.X
 */
internal class AgentFileWriteOperations(
    private val sandbox: AgentFileSandbox,
) {

    /**
     * 创建、覆盖或追加 UTF-8 文件。
     *
     * 覆盖写入通过同目录暂存文件加原子替换完成，`atomic=false` 表示文件系统不支持原子替换，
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
    ): JsonObject {
        val bytes = encodeContent(content)
        val target = sandbox.resolveForWrite(path, cwd)
        val existing = statOrNull(target)
        if (existing != null && existing.kind != AgentFileKind.FILE) {
            throw AgentFileToolException(AgentToolErrorCodes.NOT_REGULAR_FILE, "write_file 只能写入普通文件，目标不是文件。")
        }
        if (expectedRevision != null && existing?.revision != expectedRevision) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_CHANGED, "文件已变化，本次未写入；重新读取后再写。")
        }
        val atomic = writeBytes(target, bytes, append, expectedRevision, null)
        val stat = AgentFileMetadata.stat(target)
        return buildJsonObject {
            base("write_file", environment, identity)
            put("path", stat.path)
            put("revision", stat.revision)
            put("mode", if (append) WRITE_MODE_APPEND else WRITE_MODE_OVERWRITE)
            put("bytes_written", bytes.size)
            put("size_bytes", stat.sizeBytes)
            put("atomic", atomic)
        }
    }
}
