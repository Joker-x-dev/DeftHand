package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.io.IOException

/**
 * 文件工具访问沙箱。
 *
 * 工具只能访问构造时给定的根目录及其子目录。解析顺序为「确定工作目录 → 组合候选路径 →
 * 规范化 → 逐层校验包含关系」，因此 `..` 与符号链接都无法把读写引向根目录之外；
 * 写入前会先创建父目录并重新规范化目标，避免新建目录期间链接替换绕过校验。
 *
 * 根目录由应用私有工作区与应用专属外部目录组成，不接受任意共享存储路径与 content URI：
 * 共享存储的自由路径在分区存储下不可达，用户授权的目录以 SAF URI 表达，不能还原为稳定文件系统路径。
 *
 * @param roots 允许访问的根目录，至少一个
 * @throws IllegalArgumentException 根目录列表为空时
 * @author Joker.X
 */
internal class AgentFileSandbox(roots: List<File>) {

    /** 规范化后的根目录，保持声明顺序。 */
    private val canonicalRoots: List<File> = roots
        .map { root -> root.absoluteFile.canonicalFile }
        .distinct()

    init {
        require(canonicalRoots.isNotEmpty()) { "文件沙箱至少需要一个允许访问的根目录" }
    }

    /** 默认工作目录，即第一个根目录。 */
    val defaultRoot: File
        get() = canonicalRoots.first()

    /**
     * 解析读取目标。
     *
     * @param path 绝对路径或相对于工作目录的路径，空值表示工作目录本身
     * @param cwd 工作目录参数，空值使用默认工作目录
     * @return 规范化路径，保证位于允许根目录内
     * @throws AgentFileToolException 路径非法、工作目录无效或越界时
     * @author Joker.X
     */
    fun resolve(path: String?, cwd: String? = null): File = canonicalize(workingDirectory(cwd), path)

    /**
     * 解析写入目标。
     *
     * 先创建父目录，再重新规范化并复核包含关系：父目录创建期间出现的符号链接无法把写入引向沙箱之外。
     *
     * @param path 绝对路径或相对于工作目录的路径
     * @param cwd 工作目录参数，空值使用默认工作目录
     * @return 规范化路径，保证位于允许根目录内
     * @throws AgentFileToolException 路径非法、越界或父目录无法创建时
     * @author Joker.X
     */
    fun resolveForWrite(path: String?, cwd: String? = null): File {
        val target = resolve(path, cwd)
        val parent = target.parentFile
            ?: throw AgentFileToolException(AgentToolErrorCodes.INVALID_PATH, "写入目标缺少父目录")
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "无法创建父目录")
        }
        val verified = try {
            target.canonicalFile
        } catch (failure: IOException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "无法规范化写入目标", cause = failure)
        }
        requireInside(verified)
        return verified
    }

    /**
     * 解析工作目录。
     *
     * @param cwd 工作目录参数
     * @return 规范化工作目录
     * @throws AgentFileToolException 工作目录越界或不是目录时
     * @author Joker.X
     */
    private fun workingDirectory(cwd: String?): File {
        if (cwd.isNullOrBlank()) return defaultRoot
        val resolved = canonicalize(defaultRoot, cwd)
        if (!resolved.isDirectory) {
            throw AgentFileToolException(AgentToolErrorCodes.NOT_DIRECTORY, "工作目录不是目录")
        }
        return resolved
    }

    /**
     * 规范化候选路径并校验包含关系。
     *
     * @param base 相对路径的基准目录
     * @param path 候选路径
     * @return 规范化路径
     * @throws AgentFileToolException 路径非法、含 URI 或越界时
     * @author Joker.X
     */
    private fun canonicalize(base: File, path: String?): File {
        val raw = path?.trim().orEmpty()
        if (raw.indexOf('\u0000') >= 0) {
            throw AgentFileToolException(AgentToolErrorCodes.INVALID_PATH, "路径包含无效字符")
        }
        if (raw.isEmpty()) {
            requireInside(base)
            return base
        }
        if (raw.contains("://")) {
            throw AgentFileToolException(
                AgentToolErrorCodes.INVALID_PATH,
                "文件工具只接受文件系统路径，不接受 URI；读取图片请使用 read_image。",
            )
        }
        val candidate = if (File(raw).isAbsolute) File(raw) else File(base, raw)
        val canonical = try {
            candidate.canonicalFile
        } catch (failure: IOException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "无法规范化路径", cause = failure)
        }
        requireInside(canonical)
        return canonical
    }

    /**
     * 校验路径位于允许根目录内。
     *
     * @param file 待校验路径
     * @throws AgentFileToolException 越界时
     * @author Joker.X
     */
    private fun requireInside(file: File) {
        if (!isInside(file)) {
            throw AgentFileToolException(
                AgentToolErrorCodes.PATH_OUTSIDE_SANDBOX,
                "路径超出可访问范围；只能访问应用工作区内的文件，实际可用目录见本次执行上下文。",
            )
        }
    }

    /**
     * 判断路径是否位于允许根目录内。
     *
     * @param file 待判定路径
     * @return 与某个根目录相同或位于其下时为 true
     * @author Joker.X
     */
    private fun isInside(file: File): Boolean = canonicalRoots.any { root ->
        file == root || file.path.startsWith(root.path + File.separator)
    }
}
