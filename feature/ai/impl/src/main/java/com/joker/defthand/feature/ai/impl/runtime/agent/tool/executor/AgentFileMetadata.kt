package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes

/**
 * 文件工具识别的目标类型。
 *
 * 取值同时是结果载荷中的类型标记；符号链接单独成类，不按目标文件类型处理，
 * 避免链接把读写引向允许目录之外。
 *
 * @param wireName 结果载荷中的类型标记
 * @author Joker.X
 */
internal enum class AgentFileKind(val wireName: String) {

    /** 普通文件。 */
    FILE("file"),

    /** 目录。 */
    DIRECTORY("directory"),

    /** 符号链接，工具不跟随。 */
    SYMLINK("symlink"),

    /** 其他文件系统对象，例如设备节点与管道。 */
    OTHER("other"),
}

/**
 * 文件或目录的元信息。
 *
 * [revision] 是同一文件系统内的不透明版本值，由修改时间、大小与对象标识组成；
 * 文件内容变化使版本失效，用于读取、编辑与写入的并发校验。目录版本随条目增删变化，
 * 子文件内容变化不影响目录版本。
 *
 * @param path 规范绝对路径
 * @param name 末级名称
 * @param kind 目标类型
 * @param sizeBytes 文件字节数，目录为目录项大小
 * @param revision 不透明版本值
 * @param modifiedAtMillis 最后修改时间
 * @author Joker.X
 */
internal data class AgentFileStat(
    val path: String,
    val name: String,
    val kind: AgentFileKind,
    val sizeBytes: Long,
    val revision: String,
    val modifiedAtMillis: Long,
)

/**
 * 文件元信息读取。
 *
 * 统一使用不跟随符号链接的属性读取，使链接本身作为独立类型报告；读取失败按原因转换为
 * [AgentFileToolException]，由执行器映射为模型可处置的原因码。
 *
 * @author Joker.X
 */
internal object AgentFileMetadata {

    /**
     * 读取文件或目录的元信息。
     *
     * @param file 目标路径
     * @return 元信息
     * @throws AgentFileToolException 目标不存在、被拒绝访问或读取失败时
     * @author Joker.X
     */
    fun stat(file: File): AgentFileStat {
        val attributes = try {
            Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        } catch (_: NoSuchFileException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_NOT_FOUND, "文件或目录不存在：" + file.name)
        } catch (_: SecurityException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_ACCESS_DENIED, "文件访问未授权：" + file.name)
        } catch (failure: IOException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "无法读取文件元信息：" + file.name, cause = failure)
        }
        val kind = when {
            attributes.isSymbolicLink -> AgentFileKind.SYMLINK
            attributes.isRegularFile -> AgentFileKind.FILE
            attributes.isDirectory -> AgentFileKind.DIRECTORY
            else -> AgentFileKind.OTHER
        }
        val modifiedAt = attributes.lastModifiedTime().toMillis()
        val sizeBytes = attributes.size()
        return AgentFileStat(
            path = file.absolutePath,
            name = file.name,
            kind = kind,
            sizeBytes = sizeBytes,
            revision = buildRevision(modifiedAt, sizeBytes, kind, attributes.fileKey()),
            modifiedAtMillis = modifiedAt,
        )
    }

    /**
     * 读取文件或目录的版本值。
     *
     * @param file 目标路径
     * @return 不透明版本值
     * @throws AgentFileToolException 目标不可读取时
     * @author Joker.X
     */
    fun revision(file: File): String = stat(file).revision

    /**
     * 组合版本值。
     *
     * @param modifiedAtMillis 最后修改时间
     * @param sizeBytes 字节数
     * @param kind 目标类型
     * @param fileKey 文件系统对象标识，可能为空
     * @return 版本值
     * @author Joker.X
     */
    private fun buildRevision(
        modifiedAtMillis: Long,
        sizeBytes: Long,
        kind: AgentFileKind,
        fileKey: Any?,
    ): String = modifiedAtMillis.toString() + ":" + sizeBytes + ":" + kind.wireName + ":" + (fileKey?.toString() ?: "-")
}
