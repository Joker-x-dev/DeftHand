package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import java.io.IOException
import java.util.zip.ZipException
import java.util.zip.ZipFile
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 技能压缩包解压结果。
 *
 * @author Joker.X
 */
internal sealed interface SkillExtractionResult {

    /** 解压成功。 */
    data object Success : SkillExtractionResult

    /**
     * 解压失败。
     *
     * @param error 失败详情
     * @author Joker.X
     */
    data class Failure(val error: SkillInstallError) : SkillExtractionResult
}

/**
 * 技能压缩包解压器。
 *
 * 只解压检查阶段选定的技能目录，其余条目直接跳过，避免把仓库里无关内容写进私有目录。
 * 条目路径在写入前重新校验，并逐条限制解压后的字节数；目标路径必须落在暂存目录内，
 * 因此即使压缩包被替换也无法写到暂存目录之外。
 *
 * @author Joker.X
 */
internal class SkillArchiveExtractor {

    /**
     * 解压选定的技能目录。
     *
     * @param archive 压缩包文件
     * @param candidatePath 技能目录在包内的相对路径，空字符串表示包根
     * @param targetDir 暂存目录
     * @return 解压结果
     * @author Joker.X
     */
    fun extract(archive: File, candidatePath: String, targetDir: File): SkillExtractionResult {
        if (!targetDir.isDirectory && !targetDir.mkdirs()) {
            return failure(SkillInstallErrorCode.IO_ERROR, "无法创建技能暂存目录。")
        }
        val zip = try {
            ZipFile(archive)
        } catch (_: ZipException) {
            return failure(SkillInstallErrorCode.INVALID_ARCHIVE, "技能包已损坏或不是 ZIP 格式。")
        } catch (_: IOException) {
            return failure(SkillInstallErrorCode.INVALID_ARCHIVE, "技能包无法打开。")
        }
        return zip.use { opened -> extractEntries(opened, candidatePath, targetDir) }
    }

    /**
     * 逐条解压选定目录下的条目。
     *
     * @param zip 已打开的压缩包
     * @param candidatePath 技能目录相对路径
     * @param targetDir 暂存目录
     * @return 解压结果
     * @author Joker.X
     */
    private fun extractEntries(
        zip: ZipFile,
        candidatePath: String,
        targetDir: File,
    ): SkillExtractionResult {
        var totalBytes = 0L
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            val path = SkillArchiveValidation.normalizeEntry(entry.name)
                ?: return failure(
                    SkillInstallErrorCode.UNSAFE_ENTRY_PATH,
                    "技能包条目路径非法：" + entry.name,
                )
            if (entry.isDirectory) continue
            if (!isUnderCandidate(path, candidatePath)) continue
            val relative = relativeToCandidate(path, candidatePath)
            if (relative.isEmpty()) continue
            SkillPathGuard.splitSegments(relative)
                ?: return failure(
                    SkillInstallErrorCode.UNSAFE_ENTRY_PATH,
                    "技能包条目路径非法：" + path,
                )
            val target = SkillPathGuard.resolveInside(targetDir, relative)
                ?: return failure(
                    SkillInstallErrorCode.UNSAFE_ENTRY_PATH,
                    "技能包条目越出技能目录：" + path,
                )
            target.parentFile?.mkdirs()
            val written = copyEntry(zip, path, target) ?: continue
            if (written < 0) {
                return failure(
                    SkillInstallErrorCode.ENTRY_TOO_LARGE,
                    "技能包条目超过体积上限：" + path,
                )
            }
            totalBytes += written
            if (totalBytes > SkillArchiveValidation.MAX_TOTAL_BYTES) {
                return failure(
                    SkillInstallErrorCode.EXTRACTED_CONTENT_TOO_LARGE,
                    "技能包解压后总体积超过上限。",
                )
            }
        }
        val skillFile = File(targetDir, SkillPathGuard.SKILL_FILE)
        if (!skillFile.isFile) {
            return failure(SkillInstallErrorCode.INVALID_SKILL, "技能目录内缺少 SKILL.md。")
        }
        return SkillExtractionResult.Success
    }

    /**
     * 判断条目是否位于选定技能目录内。
     *
     * @param path 条目路径
     * @param candidatePath 技能目录路径
     * @return 位于目录内时为 true
     * @author Joker.X
     */
    private fun isUnderCandidate(path: String, candidatePath: String): Boolean {
        if (candidatePath.isEmpty()) return true
        return path == candidatePath || path.startsWith(candidatePath + "/")
    }

    /**
     * 去掉技能目录前缀。
     *
     * @param path 条目路径
     * @param candidatePath 技能目录路径
     * @return 技能内相对路径
     * @author Joker.X
     */
    private fun relativeToCandidate(path: String, candidatePath: String): String {
        if (candidatePath.isEmpty()) return path
        return path.removePrefix(candidatePath).removePrefix("/")
    }

    /**
     * 复制单个条目。
     *
     * @param zip 已打开的压缩包
     * @param path 条目路径
     * @param target 目标文件
     * @return 写入字节数；条目不存在时为 null，超过单条上限时为 -1
     * @author Joker.X
     */
    private fun copyEntry(zip: ZipFile, path: String, target: File): Long? {
        val entry = zip.getEntry(path) ?: return null
        val input = runCatching { zip.getInputStream(entry) }.getOrNull() ?: return null
        input.use { stream ->
            val output = runCatching { target.outputStream() }.getOrNull() ?: return null
            output.use { sink ->
                val buffer = ByteArray(BUFFER_BYTES)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > SkillArchiveValidation.MAX_ENTRY_BYTES) return -1
                    sink.write(buffer, 0, read)
                }
                return total
            }
        }
    }

    /**
     * 构造解压失败结果。
     *
     * @param code 失败原因
     * @param message 面向用户的说明
     * @return 解压失败结果
     * @author Joker.X
     */
    private fun failure(code: SkillInstallErrorCode, message: String): SkillExtractionResult =
        SkillExtractionResult.Failure(SkillInstallError(code, message))

    private companion object {

        /** 解压缓冲大小。 */
        const val BUFFER_BYTES = 8 * 1024
    }
}
