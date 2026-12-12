package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.content.Context
import java.io.File

/**
 * 技能安装临时工作区。
 *
 * 从 GitHub 安装技能时先把压缩包落到应用缓存目录，再交给技能安装事务；
 * 执行器只依赖"取得临时目录"这一能力，Android 上下文留给生产实现，
 * 使安装流程的单元测试不需要构造 Context。
 *
 * @author Joker.X
 */
internal interface AgentSkillInstallWorkspace {

    /**
     * 取得存放下载压缩包的临时目录。
     *
     * @return 临时目录，目录可能尚不存在
     * @author Joker.X
     */
    fun tempDirectory(): File
}

/**
 * 基于应用缓存目录的临时工作区。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
internal class AndroidAgentSkillInstallWorkspace(
    private val context: Context,
) : AgentSkillInstallWorkspace {

    /**
     * 取得应用缓存目录下的技能临时目录。
     *
     * @return 临时目录
     * @author Joker.X
     */
    override fun tempDirectory(): File = File(context.cacheDir, DIRECTORY_NAME)

    private companion object {

        /** 缓存目录名。 */
        const val DIRECTORY_NAME = "skill-github"
    }
}
