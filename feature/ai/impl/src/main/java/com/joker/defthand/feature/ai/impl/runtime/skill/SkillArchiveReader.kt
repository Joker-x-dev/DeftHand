package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能压缩包检查器。
 *
 * 只读地打开压缩包，逐条校验路径与体积后，解析每个 `SKILL.md` 得到候选技能。
 * 检查阶段不写入任何文件，因此检查失败不会留下垃圾；通过检查的候选目录路径交给解压器，
 * 解压器按同一套规则再次校验，防止两次读取之间压缩包被替换。
 *
 * @author Joker.X
 */
internal class SkillArchiveReader {

    /**
     * 检查压缩包内的可安装技能。
     *
     * @param archive 压缩包文件
     * @return 检查结果
     * @author Joker.X
     */
    fun inspect(archive: File): SkillArchiveInspection {
        if (!archive.isFile) {
            return failure(SkillInstallErrorCode.INVALID_ARCHIVE, "技能包不存在或不是文件。")
        }
        if (archive.length() > SkillArchiveValidation.MAX_ARCHIVE_BYTES) {
            return failure(SkillInstallErrorCode.ARCHIVE_TOO_LARGE, "技能包超过体积上限。")
        }
        val zip = try {
            ZipFile(archive)
        } catch (_: ZipException) {
            return failure(SkillInstallErrorCode.INVALID_ARCHIVE, "技能包已损坏或不是 ZIP 格式。")
        } catch (_: IOException) {
            return failure(SkillInstallErrorCode.INVALID_ARCHIVE, "技能包无法打开。")
        }
        return zip.use { opened -> inspectEntries(opened, archive) }
    }

    /**
     * 遍历条目并解析候选技能。
     *
     * @param zip 已打开的压缩包
     * @param archive 压缩包文件
     * @return 检查结果
     * @author Joker.X
     */
    private fun inspectEntries(zip: ZipFile, archive: File): SkillArchiveInspection {
        val seen = HashSet<String>()
        val skillEntries = mutableListOf<String>()
        var entryCount = 0
        var totalBytes = 0L
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            entryCount += 1
            if (entryCount > SkillArchiveValidation.MAX_ENTRIES) {
                return failure(
                    SkillInstallErrorCode.TOO_MANY_ENTRIES,
                    "技能包条目数超过 " + SkillArchiveValidation.MAX_ENTRIES + " 条。",
                )
            }
            val path = SkillArchiveValidation.normalizeEntry(entry.name)
                ?: return failure(
                    SkillInstallErrorCode.UNSAFE_ENTRY_PATH,
                    "技能包条目路径非法：" + entry.name,
                )
            if (entry.isDirectory) continue
            if (!seen.add(path)) {
                return failure(SkillInstallErrorCode.DUPLICATE_ENTRY, "技能包存在重复条目：" + path)
            }
            if (entry.size > SkillArchiveValidation.MAX_ENTRY_BYTES) {
                return failure(SkillInstallErrorCode.ENTRY_TOO_LARGE, "技能包条目超过体积上限：" + path)
            }
            if (entry.size > 0) {
                totalBytes += entry.size
                if (totalBytes > SkillArchiveValidation.MAX_TOTAL_BYTES) {
                    return failure(
                        SkillInstallErrorCode.EXTRACTED_CONTENT_TOO_LARGE,
                        "技能包解压后总体积超过上限。",
                    )
                }
            }
            if (SkillArchiveValidation.isSkillFile(path)) skillEntries += path
        }
        if (skillEntries.isEmpty()) {
            return failure(SkillInstallErrorCode.NO_SKILL_FOUND, "技能包内没有 SKILL.md。")
        }
        val candidates = skillEntries
            .mapNotNull { path -> candidateOf(zip, archive, path) }
            .distinctBy { candidate -> candidate.relativePath }
            .sortedBy { candidate -> candidate.relativePath }
        if (candidates.isEmpty()) {
            return failure(
                SkillInstallErrorCode.INVALID_SKILL,
                "技能包的 SKILL.md 缺少 name 或正文。",
            )
        }
        return SkillArchiveInspection.Success(candidates)
    }

    /**
     * 解析单个 SKILL.md 为候选技能。
     *
     * @param zip 已打开的压缩包
     * @param archive 压缩包文件
     * @param entryPath SKILL.md 条目路径
     * @return 候选技能，解析失败时为 null
     * @author Joker.X
     */
    private fun candidateOf(
        zip: ZipFile,
        archive: File,
        entryPath: String,
    ): SkillArchiveCandidate? {
        val parentPath = SkillArchiveValidation.parentPath(entryPath)
        val id = SkillArchiveValidation.deriveSkillId(parentPath, archive.name) ?: return null
        val entry = zip.getEntry(entryPath) ?: return null
        val text = readEntryText(zip, entry) ?: return null
        val skill = SkillParser.parse(id, text) ?: return null
        return SkillArchiveCandidate(
            id = id,
            name = skill.name,
            display = skill.display,
            description = skill.description,
            relativePath = parentPath.orEmpty(),
        )
    }

    /**
     * 读取压缩包条目文本。
     *
     * @param zip 已打开的压缩包
     * @param entry 条目
     * @return 文本，读取失败、超过上限或不是文本时为 null
     * @author Joker.X
     */
    private fun readEntryText(zip: ZipFile, entry: ZipEntry): String? {
        if (entry.size > SkillArchiveValidation.MAX_SKILL_FILE_BYTES) return null
        val stream = runCatching { zip.getInputStream(entry) }.getOrNull() ?: return null
        val read = SkillTextDecoder.read(stream, SkillArchiveValidation.MAX_SKILL_FILE_BYTES.toInt())
        return (read as? SkillTextRead.Text)?.text
    }

    /**
     * 构造检查失败结果。
     *
     * @param code 失败原因
     * @param message 面向用户的说明
     * @return 检查失败结果
     * @author Joker.X
     */
    private fun failure(code: SkillInstallErrorCode, message: String): SkillArchiveInspection =
        SkillArchiveInspection.Failure(SkillInstallError(code, message))
}
