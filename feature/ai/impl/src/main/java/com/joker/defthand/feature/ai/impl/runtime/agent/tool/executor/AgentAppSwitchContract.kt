package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 应用切换与应用打开工具共用的描述类型。
 *
 * 执行器只依赖这些纯数据描述，Android 包管理器、应用列表仓库与虚拟屏会话由
 * [AgentAppController] 的生产实现承接，单元测试可替换为假实现。
 *
 * @author Joker.X
 */

/**
 * 启动应用的目标画布。
 *
 * 取值与工具目录 Schema 的 `display` 枚举一致。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentLaunchDisplay {

    /** 有虚拟屏会话时在虚拟屏启动，否则回到物理主屏。 */
    @SerialName("auto")
    AUTO,

    /** 显式在后台虚拟屏启动。 */
    @SerialName("virtual")
    VIRTUAL,

    /** 显式在物理主屏前台启动。 */
    @SerialName("main")
    MAIN,
}

/**
 * 已安装应用的检索条目。
 *
 * @param packageName 应用包名
 * @param label 应用显示名
 * @param systemApp 是否为系统应用
 * @author Joker.X
 */
internal data class AgentAppEntry(
    val packageName: String,
    val label: String,
    val systemApp: Boolean,
)

/**
 * 应用检索结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentAppSearch {

    /**
     * 检索完成。
     *
     * @param entries 截断后的匹配应用
     * @param matched 截断前的匹配总数
     * @author Joker.X
     */
    data class Results(
        val entries: List<AgentAppEntry>,
        val matched: Int,
    ) : AgentAppSearch

    /** 应用列表枚举失败，无法检索。 */
    data object Unavailable : AgentAppSearch
}

/**
 * 应用启动结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentAppLaunch {

    /**
     * 启动请求已提交。
     *
     * @param packageName 目标包名
     * @param label 目标应用显示名
     * @param display 实际生效的画布，取值 main 或 virtual
     * @author Joker.X
     */
    data class Started(
        val packageName: String,
        val label: String,
        val display: String,
    ) : AgentAppLaunch

    /** 目标为本应用自身。 */
    data object SelfTarget : AgentAppLaunch

    /** 当前用户未安装目标应用。 */
    data object NotFound : AgentAppLaunch

    /** 目标已安装但没有启动入口。 */
    data object NoLaunchEntry : AgentAppLaunch

    /** 没有可用的虚拟屏会话。 */
    data object VirtualUnavailable : AgentAppLaunch

    /** 系统拒绝启动请求。 */
    data object Rejected : AgentAppLaunch
}

/**
 * URI 打开结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentUriOpen {

    /**
     * 打开请求已提交。
     *
     * @param scheme 已规范化的 URI scheme
     * @author Joker.X
     */
    data class Opened(val scheme: String) : AgentUriOpen

    /** URI 无法解析。 */
    data object Invalid : AgentUriOpen

    /** scheme 缺失或被禁止。 */
    data object SchemeUnsupported : AgentUriOpen

    /** 没有应用声明可以处理该 URI。 */
    data object Unhandled : AgentUriOpen

    /** 系统拒绝打开该 URI。 */
    data object Rejected : AgentUriOpen
}

/**
 * 应用检索、启动与 URI 打开能力。
 *
 * 读取方法在系统拒绝访问时返回失败分支，不抛出异常；应用列表与启动结果不写入日志。
 *
 * @author Joker.X
 */
internal interface AgentAppController {

    /** 本应用包名。 */
    val selfPackageName: String

    /**
     * 按关键词检索已安装应用。
     *
     * @param query 应用名或包名片段
     * @param includeSystem 是否包含系统应用
     * @param limit 最多返回数量
     * @return 检索结果
     * @author Joker.X
     */
    fun search(query: String, includeSystem: Boolean, limit: Int): AgentAppSearch

    /**
     * 判断当前用户是否安装指定包名。
     *
     * @param packageName 包名
     * @return 已安装时为 true
     * @author Joker.X
     */
    fun isInstalled(packageName: String): Boolean

    /**
     * 按应用显示名解析包名。
     *
     * @param label 应用显示名
     * @return 包名，无法唯一解析时为 null
     * @author Joker.X
     */
    fun resolveLabel(label: String): String?

    /**
     * 启动已安装应用。
     *
     * @param packageName 已校验的包名
     * @param display 目标画布
     * @return 启动结果
     * @author Joker.X
     */
    suspend fun launch(packageName: String, display: AgentLaunchDisplay): AgentAppLaunch

    /**
     * 使用系统外部应用打开 URI。
     *
     * @param uri 已校验的 URI 文本
     * @return 打开结果
     * @author Joker.X
     */
    suspend fun openUri(uri: String): AgentUriOpen
}
