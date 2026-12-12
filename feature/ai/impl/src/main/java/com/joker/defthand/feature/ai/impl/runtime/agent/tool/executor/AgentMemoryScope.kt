package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 记忆作用域。
 *
 * 记忆按作用域隔离存储：全局记忆跨会话共享，会话记忆只属于单个对话，键名空间用于隔离技能、
 * 角色等相互独立的记忆集合。作用域转换成稳定的存储键，键名由作用域类型与名称组成，
 * 名称只允许字母、数字、下划线、短横线与点，避免不同作用域在存储层重叠。
 *
 * @author Joker.X
 */
internal sealed interface AgentMemoryScope {

    /** 存储键，由作用域类型与名称组成。 */
    val storageKey: String

    /** 结果载荷中的作用域类型。 */
    val kind: String

    /** 结果载荷中的作用域名称。 */
    val label: String

    /**
     * 全局作用域，跨会话共享。
     *
     * @author Joker.X
     */
    object Global : AgentMemoryScope {

        /** 存储键。 */
        override val storageKey: String = "global"

        /** 作用域类型。 */
        override val kind: String = "global"

        /** 作用域名称。 */
        override val label: String = "global"
    }

    /**
     * 会话作用域，只属于单个对话。
     *
     * @param sessionId 会话标识
     * @author Joker.X
     */
    data class Session(val sessionId: String) : AgentMemoryScope {

        init {
            require(isValidName(sessionId)) { "会话标识非法" }
        }

        /** 存储键。 */
        override val storageKey: String
            get() = "session/" + sessionId

        /** 作用域类型。 */
        override val kind: String
            get() = "session"

        /** 作用域名称。 */
        override val label: String
            get() = sessionId
    }

    /**
     * 键名空间作用域，隔离独立的记忆集合。
     *
     * @param name 空间名称
     * @author Joker.X
     */
    data class Namespace(val name: String) : AgentMemoryScope {

        init {
            require(isValidName(name)) { "命名空间名称非法" }
        }

        /** 存储键。 */
        override val storageKey: String
            get() = "namespace/" + name

        /** 作用域类型。 */
        override val kind: String
            get() = "namespace"

        /** 作用域名称。 */
        override val label: String
            get() = name
    }

    companion object {

        /** 作用域名称字符上限。 */
        const val MAX_NAME_CHARS = 128

        /**
         * 判断作用域名称是否合法。
         *
         * @param value 名称
         * @return 非空、长度受限且只包含安全字符时为 true
         * @author Joker.X
         */
        fun isValidName(value: String): Boolean =
            value.isNotEmpty() &&
                value.length <= MAX_NAME_CHARS &&
                value.all { character ->
                    character.isLetterOrDigit() || character == '_' || character == '-' || character == '.'
                }
    }
}

/**
 * 当前记忆作用域来源。
 *
 * 工具执行层不感知对话会话，作用域由上层在构造仓库时绑定；默认实现返回全局作用域，
 * 需要会话级隔离时注入返回 [AgentMemoryScope.Session] 的实现，工具参数与 Schema 保持不变。
 *
 * @author Joker.X
 */
internal fun interface AgentMemoryScopeSource {

    /**
     * 返回当前作用域。
     *
     * @return 当前记忆作用域
     * @author Joker.X
     */
    fun current(): AgentMemoryScope
}

/**
 * 全局作用域来源。
 *
 * 记忆工具的默认作用域：跨会话稳定事实写入全局记忆，与会话内容隔离。
 *
 * @author Joker.X
 */
internal class GlobalAgentMemoryScopeSource : AgentMemoryScopeSource {

    /**
     * 返回全局作用域。
     *
     * @return 全局记忆作用域
     * @author Joker.X
     */
    override fun current(): AgentMemoryScope = AgentMemoryScope.Global
}
