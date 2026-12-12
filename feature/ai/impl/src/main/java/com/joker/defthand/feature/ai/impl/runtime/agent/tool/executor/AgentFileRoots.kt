package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.content.Context
import java.io.File

/**
 * 文件工具允许访问的根目录。
 *
 * 根目录限定为应用私有的工作区与应用专属外部目录：前者位于应用私有文件区、缓存区内，
 * 后者是分区存储下应用唯一可自由读写的共享存储位置。应用私有文件区的其余部分（键值存储、
 * 数据库、会话截图等）不在根目录内，工具无法读取这些数据。
 *
 * @author Joker.X
 */
internal object AgentFileRoots {

    /** 工作区目录名，应用私有文件区与外部目录共用。 */
    const val WORKSPACE_DIRECTORY = "agent-workspace"

    /**
     * 列出当前设备上可用的工作区根目录。
     *
     * 外部目录不可用（存储被卸载或未挂载）时只返回私有目录，不使工具整体不可用；
     * 目录不存在时创建，使工作区在首次使用时即可列举与写入。
     *
     * @param context 应用上下文
     * @return 允许访问的根目录，第一项为默认工作目录
     * @author Joker.X
     */
    fun workspaceRoots(context: Context): List<File> = listOfNotNull(
        File(context.filesDir, WORKSPACE_DIRECTORY),
        File(context.cacheDir, WORKSPACE_DIRECTORY),
        context.getExternalFilesDir(null)?.let { directory -> File(directory, WORKSPACE_DIRECTORY) },
    ).onEach { root -> runCatching { root.mkdirs() } }
}
