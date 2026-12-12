package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MAX_EDIT_BYTES
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.TEMP_FILE_PREFIX
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.TEMP_FILE_SUFFIX
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.invalidArgument
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.readAllBytes
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.sha256
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.statOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 文件原子写入器。
 *
 * 覆盖写入先写同目录暂存文件再原子替换，文件系统不支持原子移动时降级为普通替换；追加写入直接写入文件尾部。
 * 写入前按期望版本与内容摘要复核目标未被外部改动，暂存文件在失败时清理。
 *
 * @author Joker.X
 */
internal object AgentFileAtomicWriter {

    /**
     * 写入字节，覆盖时原子替换。
     *
     * @param target 目标文件
     * @param bytes 内容
     * @param append 是否追加
     * @param expectedRevision 期望版本
     * @param expectedSha256 期望内容摘要
     * @return 是否以原子替换完成覆盖写入
     * @author Joker.X
     */
    internal fun writeBytes(
        target: File,
        bytes: ByteArray,
        append: Boolean,
        expectedRevision: String?,
        expectedSha256: String?,
    ): Boolean {
        if (append) {
            try {
                FileOutputStream(target, true).use { output ->
                    output.write(bytes)
                    output.fd.sync()
                }
            } catch (_: SecurityException) {
                throw AgentFileToolException(AgentToolErrorCodes.FILE_ACCESS_DENIED, "文件访问未授权。")
            } catch (failure: IOException) {
                throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "文件写入失败。", cause = failure)
            }
            return false
        }
        val parent = target.parentFile
            ?: throw invalidArgument("写入目标缺少父目录。")
        val temporary = try {
            File.createTempFile(TEMP_FILE_PREFIX, TEMP_FILE_SUFFIX, parent)
        } catch (failure: IOException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "无法创建写入用暂存文件。", cause = failure)
        }
        try {
            try {
                FileOutputStream(temporary).use { output ->
                    output.write(bytes)
                    output.fd.sync()
                }
            } catch (_: SecurityException) {
                throw AgentFileToolException(AgentToolErrorCodes.FILE_ACCESS_DENIED, "文件访问未授权。")
            } catch (failure: IOException) {
                throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "文件写入失败。", cause = failure)
            }
            verifyWriteConditions(target, expectedRevision, expectedSha256)
            return try {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
                true
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                false
            } catch (failure: IOException) {
                throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "文件替换失败。", cause = failure)
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    /**
     * 校验写入前置条件。
     *
     * @param target 目标文件
     * @param expectedRevision 期望版本
     * @param expectedSha256 期望内容摘要
     * @author Joker.X
     */
    internal fun verifyWriteConditions(
        target: File,
        expectedRevision: String?,
        expectedSha256: String?,
    ) {
        if (expectedRevision == null && expectedSha256 == null) return
        val current = statOrNull(target)
        if (expectedRevision != null && current?.revision != expectedRevision) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_CHANGED, "文件已变化，本次未写入；重新读取后再写。")
        }
        if (expectedSha256 != null) {
            val size = current?.sizeBytes ?: throw AgentFileToolException(
                AgentToolErrorCodes.FILE_CHANGED,
                "文件已变化，本次未写入。",
            )
            if (size > MAX_EDIT_BYTES) {
                throw AgentFileToolException(AgentToolErrorCodes.FILE_TOO_LARGE, "精确替换只支持不超过 512 KiB 的文本文件。")
            }
            if (sha256(readAllBytes(target, size)) != expectedSha256) {
                throw AgentFileToolException(AgentToolErrorCodes.FILE_CHANGED, "文件内容已变化，本次未写入。")
            }
        }
    }
}
