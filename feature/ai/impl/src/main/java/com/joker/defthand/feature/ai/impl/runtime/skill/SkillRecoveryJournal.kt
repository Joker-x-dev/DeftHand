package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.joker.defthand.feature.ai.impl.markdown.child
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 安装事务阶段。
 *
 * 阶段是恢复动作的唯一依据：暂存完成后才能发生覆盖，覆盖完成后才能提交。
 * 每个阶段在进入前先落盘，恢复时按阶段判断该回滚还是该清理。
 *
 * @author Joker.X
 */
internal enum class SkillInstallPhase(val value: String) {

    /** 新版本已解压到暂存目录，尚未改动旧版本。 */
    STAGED("STAGED"),

    /** 旧版本已移入回收目录，新版本尚未落位。 */
    BACKED_UP("BACKED_UP"),

    /** 新版本已落位，只剩清理。 */
    COMMITTED("COMMITTED"),
    ;

    companion object {

        /**
         * 按名称解析阶段。
         *
         * @param value 阶段名称
         * @return 阶段，未知名称时为 null
         * @author Joker.X
         */
        fun of(value: String): SkillInstallPhase? =
            entries.firstOrNull { phase -> phase.value == value }
    }
}

/**
 * 安装事务记录。
 *
 * 所有路径都相对技能根目录保存，根目录整体迁移时日志仍然可读。
 *
 * @param operationId 事务标识，同时用于暂存、回收与日志文件名
 * @param skillId 目标技能标识
 * @param phase 当前阶段
 * @param stagingRelative 暂存目录相对路径
 * @param trashRelative 回收目录相对路径
 * @author Joker.X
 */
@Serializable
internal data class SkillInstallJournalRecord(
    val operationId: String,
    val skillId: String,
    val phase: String,
    val stagingRelative: String,
    val trashRelative: String,
)

/**
 * 安装事务日志与恢复。
 *
 * 安装要在「旧版本移走」和「新版本落位」之间维护一致性，进程若在中间被杀掉，会留下半装状态：
 * 目标目录缺失、暂存目录残留、最新版本未生效。本类在每次不可逆操作前写入阶段，启动时按阶段
 * 回滚或清理，使技能目录要么是旧版本，要么是新版本。
 *
 * 日志目录、暂存目录与回收目录都以点开头，技能枚举会跳过它们，恢复过程不会把中间产物当成技能。
 * 阶段写入失败时调用方必须中止安装，因此 [mark] 以布尔值回传写入结果，不使用静默容错。
 *
 * @param root 技能根目录
 * @param mover 目录移动与删除实现
 * @author Joker.X
 */
internal class SkillRecoveryJournal(
    private val root: File,
    private val mover: SkillFileMover = AtomicSkillFileMover,
) {

    /**
     * 构造一次安装事务记录，初始阶段为暂存。
     *
     * @param operationId 事务标识
     * @param skillId 目标技能标识
     * @return 事务记录
     * @author Joker.X
     */
    fun begin(operationId: String, skillId: String): SkillInstallJournalRecord =
        SkillInstallJournalRecord(
            operationId = operationId,
            skillId = skillId,
            phase = SkillInstallPhase.STAGED.value,
            stagingRelative = STAGING_DIR + "/" + operationId,
            trashRelative = TRASH_DIR + "/" + operationId,
        )

    /**
     * 记录事务进入新阶段。
     *
     * @param record 事务记录
     * @param phase 新阶段
     * @return 写入成功时为更新后的记录，失败时为 null
     * @author Joker.X
     */
    fun mark(record: SkillInstallJournalRecord, phase: SkillInstallPhase): SkillInstallJournalRecord? {
        val updated = record.copy(phase = phase.value)
        return if (write(updated)) updated else null
    }

    /**
     * 结束事务并清理中间目录。
     *
     * @param record 事务记录
     * @author Joker.X
     */
    fun clear(record: SkillInstallJournalRecord) {
        deleteWithoutFollowingLinks(journalFile(record.operationId))
        deleteWithoutFollowingLinks(File(root, record.trashRelative))
        deleteWithoutFollowingLinks(File(root, record.stagingRelative))
        // 中间目录按事务创建，事务结束后容器为空即删除，避免技能根目录长期残留空壳目录。
        pruneEmptyContainer(STAGING_DIR)
        pruneEmptyContainer(TRASH_DIR)
    }

    /**
     * 删除空的中间容器目录。
     *
     * @param directory 目录名
     * @author Joker.X
     */
    private fun pruneEmptyContainer(directory: String) {
        val container = File(root, directory)
        if (container.isDirectory && container.listFiles().orEmpty().isEmpty()) {
            deleteWithoutFollowingLinks(container)
        }
    }

    /**
     * 暂存目录绝对路径。
     *
     * @param record 事务记录
     * @return 暂存目录
     * @author Joker.X
     */
    fun stagingOf(record: SkillInstallJournalRecord): File = File(root, record.stagingRelative)

    /**
     * 回收目录中旧版本所在路径。
     *
     * @param record 事务记录
     * @return 旧版本目录
     * @author Joker.X
     */
    fun trashOf(record: SkillInstallJournalRecord): File =
        File(root, record.trashRelative + "/" + record.skillId)

    /**
     * 按日志恢复未完成事务。
     *
     * 返回已处理的事务标识，供调用方决定是否刷新技能目录；无法解析的日志被删除，
     * 其残留目录在最后的孤儿清理中统一移除。
     *
     * @return 已恢复的事务标识
     * @author Joker.X
     */
    fun recover(): List<String> {
        val journalDir = File(root, JOURNAL_DIR)
        val files = journalDir.listFiles()
            ?.filter { file -> file.isFile && file.name.endsWith(JOURNAL_SUFFIX) }
            ?.sortedBy { file -> file.name }
            .orEmpty()
        val recovered = mutableListOf<String>()
        files.forEach { file ->
            val record = readRecord(file)
            if (record == null) {
                deleteWithoutFollowingLinks(file)
                return@forEach
            }
            restore(record)
            deleteWithoutFollowingLinks(file)
            recovered += record.operationId
        }
        cleanOrphans()
        return recovered
    }

    /**
     * 按阶段回滚或清理单个事务。
     *
     * @param record 事务记录
     * @author Joker.X
     */
    private fun restore(record: SkillInstallJournalRecord) {
        val phase = SkillInstallPhase.of(record.phase)
        // 阶段无法识别时按最保守的回滚处理，优先保住旧版本。
        if (phase != SkillInstallPhase.COMMITTED) rollback(record)
        deleteWithoutFollowingLinks(stagingOf(record))
        deleteWithoutFollowingLinks(File(root, record.trashRelative))
    }

    /**
     * 恢复旧版本并清掉可能已落位的新版本。
     *
     * @param record 事务记录
     * @author Joker.X
     */
    private fun rollback(record: SkillInstallJournalRecord) {
        val target = File(root, record.skillId)
        val backup = trashOf(record)
        if (!backup.exists()) {
            deleteWithoutFollowingLinks(target)
            return
        }
        deleteWithoutFollowingLinks(target)
        runCatching { mover.move(backup, target) }
    }

    /**
     * 清理没有日志引用的暂存与回收目录。
     *
     * @author Joker.X
     */
    private fun cleanOrphans() {
        listOf(STAGING_DIR, TRASH_DIR).forEach { directory ->
            File(root, directory).listFiles()?.forEach { child ->
                deleteWithoutFollowingLinks(child)
            }
        }
        deleteWithoutFollowingLinks(File(root, STAGING_DIR))
        deleteWithoutFollowingLinks(File(root, TRASH_DIR))
    }

    /**
     * 原子写入事务记录。
     *
     * @param record 事务记录
     * @return 写入成功时为 true
     * @author Joker.X
     */
    private fun write(record: SkillInstallJournalRecord): Boolean = runCatching {
        val directory = ensureDirectory(File(root, JOURNAL_DIR))
        val target = journalFile(record.operationId)
        val temporary = File(directory, record.operationId + TEMPORARY_SUFFIX)
        temporary.writeText(json.encodeToString(SkillInstallJournalRecord.serializer(), record))
        if (!temporary.renameTo(target)) {
            target.writeText(temporary.readText())
            temporary.delete()
        }
        target.isFile
    }.getOrDefault(false)

    /**
     * 读取事务记录。
     *
     * @param file 日志文件
     * @return 事务记录，内容非法时为 null
     * @author Joker.X
     */
    private fun readRecord(file: File): SkillInstallJournalRecord? {
        val text = runCatching { file.readText() }.getOrNull() ?: return null
        val record = runCatching {
            json.decodeFromString(SkillInstallJournalRecord.serializer(), text)
        }.getOrNull() ?: return null
        return record.takeIf { candidate -> isSafeRecord(candidate) }
    }

    /**
     * 校验事务记录中的路径约束。
     *
     * 日志位于应用私有目录，仍需防住被篡改的记录把恢复动作引向技能根目录之外。
     *
     * @param record 事务记录
     * @return 路径合法时为 true
     * @author Joker.X
     */
    private fun isSafeRecord(record: SkillInstallJournalRecord): Boolean {
        if (!SkillPathGuard.isSafeSkillId(record.skillId)) return false
        if (record.operationId.isEmpty() || record.operationId.contains('/')) return false
        if (!record.stagingRelative.startsWith(STAGING_DIR + "/")) return false
        if (!record.trashRelative.startsWith(TRASH_DIR + "/")) return false
        if (SkillPathGuard.splitSegments(record.stagingRelative) == null) return false
        return SkillPathGuard.splitSegments(record.trashRelative) != null
    }

    /**
     * 日志文件路径。
     *
     * @param operationId 事务标识
     * @return 日志文件
     * @author Joker.X
     */
    private fun journalFile(operationId: String): File =
        File(root, JOURNAL_DIR + "/" + operationId + JOURNAL_SUFFIX)

    private companion object {

        /** 日志目录名。 */
        const val JOURNAL_DIR = ".journal"

        /** 暂存目录名。 */
        const val STAGING_DIR = ".staging"

        /** 回收目录名。 */
        const val TRASH_DIR = ".trash"

        /** 日志文件后缀。 */
        const val JOURNAL_SUFFIX = ".json"

        /** 日志写入临时文件后缀。 */
        const val TEMPORARY_SUFFIX = ".json.tmp"

        /** 日志编解码器。 */
        val json: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
