package com.joker.defthand.core.automation.privilege

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 被动识别直接 Root 入口，执行身份由连接服务的 UID 确定。 */
object RootSupport {

    /**
     * 检查应用可见的 su 文件，不执行命令，避免触发授权请求。
     *
     * @return 是否发现可执行的 su 文件
     */
    suspend fun detectProvider(): Boolean = withContext(Dispatchers.IO) {
        hasExecutableSu(System.getenv("PATH").orEmpty())
    }

    /**
     * 仅检查绝对路径，忽略空目录和应用无权访问的目录。
     *
     * @param path 进程的命令搜索路径
     * @return 是否存在候选入口
     */
    internal fun hasExecutableSu(path: String): Boolean =
        path.split(File.pathSeparatorChar).any { directory ->
            val file = File(directory, "su")
            try {
                File(directory).isAbsolute && file.isFile && file.canExecute()
            } catch (_: SecurityException) {
                false
            }
        }
}
