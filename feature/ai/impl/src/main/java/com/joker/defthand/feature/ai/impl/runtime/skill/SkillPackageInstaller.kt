package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能包安装器。
 *
 * 安装是一次跨多步的文件事务：检查压缩包、解压到暂存目录、备份旧版本、落位新版本、清理。
 * 本类只负责编排与失败处置，解压、检查、恢复分别由 [SkillArchiveReader]、
 * [SkillArchiveExtractor]、[SkillRecoveryJournal] 承担，避免一个类同时拥有压缩包格式知识
 * 与文件事务状态机。
 *
 * 失败处置分两种：能确定旧版本仍在时立即回滚并返回失败；回滚本身失败时保留事务日志与备份，
 * 由下一次启动的 [recoverPendingOperations] 继续恢复，并以 recoveryRequired 告知调用方。
 *
 * @param root 技能根目录
 * @param builtinSkillIds 内置技能标识提供者，用于拒绝覆盖内置技能
 * @param reader 压缩包检查器
 * @param extractor 压缩包解压器
 * @param mover 目录移动与删除实现
 * @author Joker.X
 */
internal class SkillPackageInstaller(
    private val root: File,
    private val builtinSkillIds: () -> Set<String>,
    private val reader: SkillArchiveReader = SkillArchiveReader(),
    private val extractor: SkillArchiveExtractor = SkillArchiveExtractor(),
    private val mover: SkillFileMover = AtomicSkillFileMover,
) {

    /** 安装事务日志。 */
    private val journal = SkillRecoveryJournal(root, mover)

    /** 安装与卸载互斥锁，避免两个事务同时改动同一目录。 */
    private val lock = ReentrantLock()

    /**
     * 恢复上次未完成的安装事务。
     *
     * @return 已恢复的事务标识
     * @author Joker.X
     */
    fun recoverPendingOperations(): List<String> = lock.withLock { journal.recover() }

    /**
     * 检查压缩包内的可安装技能。
     *
     * @param archive 压缩包文件
     * @return 检查结果
     * @author Joker.X
     */
    fun inspect(archive: File): SkillArchiveInspection = reader.inspect(archive)

    /**
     * 安装压缩包内的技能。
     *
     * @param archive 压缩包文件
     * @param candidatePath 技能目录在包内的相对路径，空值表示包内只有一个技能
     * @param replaceExisting 目标已存在时是否覆盖
     * @return 安装结果
     * @author Joker.X
     */
    fun install(
        archive: File,
        candidatePath: String?,
        replaceExisting: Boolean = false,
    ): SkillInstallResult = lock.withLock {
        journal.recover()
        val candidate = selectCandidate(archive, candidatePath)
            ?: return@withLock selectionFailure(archive, candidatePath)
        if (!SkillPathGuard.isSafeSkillId(candidate.id)) {
            return@withLock failure(
                SkillInstallErrorCode.INVALID_SKILL_ID,
                "技能目录名 " + candidate.id + " 不能作为技能标识。",
            )
        }
        if (candidate.id in builtinSkillIds()) {
            return@withLock failure(
                SkillInstallErrorCode.BUILTIN_CONFLICT,
                "内置技能 " + candidate.id + " 不能被覆盖。",
                skillId = candidate.id,
            )
        }
        val target = File(root, candidate.id)
        if (target.exists() && !replaceExisting) {
            return@withLock failure(
                SkillInstallErrorCode.TARGET_EXISTS,
                "已存在同名技能 " + candidate.id + "，先卸载或选择覆盖安装。",
                skillId = candidate.id,
            )
        }
        val operationId = UUID.randomUUID().toString().replace("-", "")
        val started = journal.begin(operationId, candidate.id)
        val record = journal.mark(started, SkillInstallPhase.STAGED)
            ?: return@withLock failure(
                SkillInstallErrorCode.IO_ERROR,
                "无法写入安装事务日志。",
            )
        val staging = journal.stagingOf(record)
        when (val extraction = extractor.extract(archive, candidate.relativePath, staging)) {
            is SkillExtractionResult.Failure -> return@withLock abort(record, extraction.error)
            SkillExtractionResult.Success -> Unit
        }
        val stagedSkill = readStagedSkill(staging) ?: return@withLock abort(
            record,
            SkillInstallError(SkillInstallErrorCode.INVALID_SKILL, "技能目录内的 SKILL.md 无法解析。"),
        )
        val backedUpRecord = journal.mark(record, SkillInstallPhase.BACKED_UP)
            ?: return@withLock abort(
                record,
                SkillInstallError(SkillInstallErrorCode.IO_ERROR, "无法写入安装事务日志。"),
            )
        val backup = journal.trashOf(backedUpRecord)
        if (target.exists()) {
            val backedUp = runCatching { mover.move(target, backup) }.isSuccess
            if (!backedUp) {
                return@withLock abort(
                    backedUpRecord,
                    SkillInstallError(SkillInstallErrorCode.IO_ERROR, "旧版本备份失败，安装已中止。"),
                )
            }
        }
        val committed = runCatching { mover.move(staging, target) }.isSuccess
        if (!committed) {
            return@withLock abort(
                backedUpRecord,
                SkillInstallError(
                    SkillInstallErrorCode.COMMIT_FAILED,
                    "新版本落位失败，旧版本已恢复。",
                ),
            )
        }
        journal.mark(backedUpRecord, SkillInstallPhase.COMMITTED)
        journal.clear(backedUpRecord)
        SkillInstallResult.Success(
            listOf(
                InstalledSkill(
                    id = candidate.id,
                    display = stagedSkill.display,
                    description = stagedSkill.description,
                ),
            ),
        )
    }

    /**
     * 卸载已安装技能。
     *
     * 内置技能不可卸载；删除只作用于技能根目录内的真实目录，不跟随符号链接。
     *
     * @param skillId 技能标识
     * @return 卸载结果
     * @author Joker.X
     */
    fun uninstall(skillId: String): SkillRemoveResult = lock.withLock {
        journal.recover()
        val id = SkillPathGuard.normalizeSkillId(skillId)
            ?: return@withLock SkillRemoveResult.Failure(
                SkillInstallError(SkillInstallErrorCode.INVALID_SKILL_ID, "技能标识非法。"),
            )
        if (id in builtinSkillIds()) {
            return@withLock SkillRemoveResult.Failure(
                SkillInstallError(SkillInstallErrorCode.BUILTIN_CONFLICT, "内置技能不能卸载。"),
            )
        }
        val target = SkillPathGuard.resolveInside(root, id)
            ?: return@withLock SkillRemoveResult.Failure(
                SkillInstallError(SkillInstallErrorCode.IO_ERROR, "技能不存在或已被移除。"),
            )
        if (!target.isDirectory) {
            return@withLock SkillRemoveResult.Failure(
                SkillInstallError(SkillInstallErrorCode.IO_ERROR, "技能不存在或已被移除。"),
            )
        }
        val deleted = runCatching { deleteWithoutFollowingLinks(target) }.getOrDefault(false)
        if (!deleted) {
            return@withLock SkillRemoveResult.Failure(
                SkillInstallError(SkillInstallErrorCode.IO_ERROR, "技能目录删除失败。"),
            )
        }
        SkillRemoveResult.Success
    }

    /**
     * 选定要安装的候选技能。
     *
     * @param archive 压缩包文件
     * @param candidatePath 技能目录相对路径
     * @return 候选技能，检查失败或选择不唯一时为 null
     * @author Joker.X
     */
    private fun selectCandidate(archive: File, candidatePath: String?): SkillArchiveCandidate? {
        val inspection = reader.inspect(archive)
        if (inspection !is SkillArchiveInspection.Success) return null
        val normalized = normalizeCandidatePath(candidatePath)
        if (normalized.isEmpty()) return inspection.candidates.singleOrNull()
        inspection.candidates.firstOrNull { candidate -> candidate.relativePath == normalized }
            ?.let { candidate -> return candidate }
        // GitHub 归档把整个仓库放进一个顶层目录，而目录树接口返回的是仓库相对路径；
        // 因此再按目录后缀匹配一次，并且只接受唯一命中，避免装到同名但无关的技能。
        return inspection.candidates
            .filter { candidate -> candidate.relativePath.endsWith("/" + normalized) }
            .singleOrNull()
    }

    /**
     * 收敛调用方给出的技能目录路径。
     *
     * @param candidatePath 技能目录相对路径
     * @return 收敛后的路径，包根为空字符串
     * @author Joker.X
     */
    private fun normalizeCandidatePath(candidatePath: String?): String {
        val raw = candidatePath?.trim().orEmpty()
        if (raw.isEmpty() || raw == "." || raw == "./") return ""
        val trimmed = raw.removePrefix("/").removeSuffix("/")
        return SkillPathGuard.normalizeRelativePath(trimmed).orEmpty()
    }

    /**
     * 构造候选选择失败结果。
     *
     * 检查失败时原样返回检查器的原因，避免把「包损坏」误报成「没有选技能」。
     *
     * @param archive 压缩包文件
     * @param candidatePath 技能目录相对路径
     * @return 安装失败结果
     * @author Joker.X
     */
    private fun selectionFailure(archive: File, candidatePath: String?): SkillInstallResult {
        val inspection = reader.inspect(archive)
        if (inspection is SkillArchiveInspection.Failure) {
            return SkillInstallResult.Failure(inspection.error)
        }
        val count = (inspection as SkillArchiveInspection.Success).candidates.size
        val normalized = normalizeCandidatePath(candidatePath)
        val message = if (normalized.isEmpty()) {
            "技能包包含 " + count + " 个技能，需要指定要安装的目录。"
        } else {
            "技能包内没有目录 " + normalized + "。"
        }
        return failure(SkillInstallErrorCode.INVALID_SELECTION, message)
    }

    /**
     * 读取暂存目录中解析后的技能。
     *
     * @param staging 暂存目录
     * @return 技能，文件缺失或无法解析时为 null
     * @author Joker.X
     */
    private fun readStagedSkill(staging: File): Skill? {
        val target = SkillPathGuard.resolveInside(staging, SkillPathGuard.SKILL_FILE) ?: return null
        val text = (SkillTextDecoder.readFile(target, SkillTextDecoder.MAX_SKILL_BYTES)
            as? SkillTextRead.Text)?.text ?: return null
        return SkillParser.parse(staging.name, text)
    }

    /**
     * 中止安装并回滚。
     *
     * 备份存在时先删掉可能已落位的新版本再恢复旧版本；回滚成功才清除事务日志，
     * 否则保留日志与备份交给下次启动恢复。
     *
     * @param record 事务记录
     * @param error 触发中止的错误
     * @return 安装失败结果
     * @author Joker.X
     */
    private fun abort(record: SkillInstallJournalRecord, error: SkillInstallError): SkillInstallResult {
        val target = File(root, record.skillId)
        val backup = journal.trashOf(record)
        val rolledBack = runCatching {
            if (backup.exists()) {
                mover.delete(target)
                mover.move(backup, target)
            }
            deleteWithoutFollowingLinks(journal.stagingOf(record))
        }.isSuccess
        if (rolledBack) {
            journal.clear(record)
            return SkillInstallResult.Failure(error)
        }
        return SkillInstallResult.Failure(error, recoveryRequired = true)
    }

    /**
     * 构造安装失败结果。
     *
     * @param code 失败原因
     * @param message 面向用户的说明
     * @return 安装失败结果
     * @author Joker.X
     */
    private fun failure(
        code: SkillInstallErrorCode,
        message: String,
        skillId: String? = null,
    ): SkillInstallResult = SkillInstallResult.Failure(
        error = SkillInstallError(code, message),
        skillId = skillId,
    )
}
