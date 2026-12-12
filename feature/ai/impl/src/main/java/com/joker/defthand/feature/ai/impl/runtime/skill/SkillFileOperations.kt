package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import com.joker.defthand.feature.ai.impl.markdown.child

/**
 * 技能目录移动与删除。
 *
 * 安装事务需要在不同挂载点之间移动目录，同时要保证删除时不跟随符号链接；
 * 抽象成接口后，事务与恢复可以注入会失败或会记录调用的实现，用来验证回滚路径。
 *
 * @author Joker.X
 */
internal interface SkillFileMover {

    /**
     * 移动文件或目录。
     *
     * @param source 源路径
     * @param target 目标路径，父目录不存在时由实现创建
     * @author Joker.X
     */
    fun move(source: File, target: File)

    /**
     * 删除文件或目录。
     *
     * @param target 目标路径，不存在时视为成功
     * @author Joker.X
     */
    fun delete(target: File)
}

/**
 * 基于文件系统原子移动的实现。
 *
 * 同一文件系统内优先使用原子移动；跨文件系统时退回普通移动，失败由事务层回滚。
 * 删除只删除真实文件与目录，遇到符号链接只删除链接本身，不进入链接目标。
 *
 * @author Joker.X
 */
internal object AtomicSkillFileMover : SkillFileMover {

    /**
     * 移动文件或目录。
     *
     * @param source 源路径
     * @param target 目标路径
     * @author Joker.X
     */
    override fun move(source: File, target: File) {
        target.parentFile?.mkdirs()
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath())
        }
    }

    /**
     * 删除文件或目录。
     *
     * @param target 目标路径
     * @author Joker.X
     */
    override fun delete(target: File) {
        deleteWithoutFollowingLinks(target)
    }
}

/**
 * 删除文件或目录且不跟随符号链接。
 *
 * @param target 目标路径
 * @return 删除后目标不存在时为 true
 * @author Joker.X
 */
internal fun deleteWithoutFollowingLinks(target: File): Boolean {
    if (!target.exists() && !Files.isSymbolicLink(target.toPath())) return true
    if (Files.isSymbolicLink(target.toPath()) || !target.isDirectory) {
        return runCatching { target.delete() }.getOrDefault(false)
    }
    val children = target.listFiles()?.toList().orEmpty()
    children.forEach { child -> deleteWithoutFollowingLinks(child) }
    return runCatching { target.delete() }.getOrDefault(false)
}

/**
 * 创建目录并返回自身。
 *
 * @param directory 目标目录
 * @return 目录
 * @author Joker.X
 */
internal fun ensureDirectory(directory: File): File {
    directory.mkdirs()
    return directory
}
