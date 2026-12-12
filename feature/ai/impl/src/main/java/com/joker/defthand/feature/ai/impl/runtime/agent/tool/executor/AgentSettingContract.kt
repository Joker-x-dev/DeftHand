package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Android 用户作用域校验。
 *
 * 设备类工具只允许操作应用所属用户：跨用户与工作资料的写入既无授权依据，
 * 也会让读回验证落在错误的用户上。请求的用户与应用所属用户一致时按默认用户处理。
 *
 * @author Joker.X
 */
internal object AgentDeviceUserScope {

    /**
     * 解析生效的用户 ID。
     *
     * @param requested 模型给出的用户 ID，未提供时为 null
     * @param currentUserId 应用所属用户 ID
     * @return 生效的用户 ID，请求了其他用户时为 null
     * @author Joker.X
     */
    fun resolve(requested: Int?, currentUserId: Int): Int? = when {
        requested == null -> currentUserId
        requested < 0 -> null
        requested == currentUserId -> currentUserId
        else -> null
    }

    /**
     * 构造跨用户请求的失败结果。
     *
     * @param requested 模型给出的用户 ID
     * @return 失败结果
     * @author Joker.X
     */
    fun scopeFailure(requested: Int?): AgentToolOutcome = AgentToolOutcome.failure(
        code = AgentToolErrorCodes.USER_SCOPE_UNSUPPORTED,
        message = "只支持应用所属用户，无法操作 user_id=" + requested +
            "；改为不传 user_id 或使用当前用户。",
    )
}

/**
 * Android Settings 读写约束。
 *
 * 键名与取值只接受已校验的形态：键名限定为标识符字符集，命名空间来自枚举，取值只做长度与
 * 控制字符校验。命令以参数数组投递，取值即使包含空格、引号或分号也只占一个 argv 位置，
 * 不会被 shell 解析；因此校验目标是拒绝越权键名与畸形值，而不是转义。
 *
 * @author Joker.X
 */
internal object AgentSettingContract {

    /** 键名最大长度，与工具 Schema 的 maxLength 一致。 */
    const val MAX_KEY_LENGTH = 200

    /** 设置值最大长度，与工具 Schema 的 maxLength 一致。 */
    const val MAX_VALUE_LENGTH = 2_000

    /** 合法键名：以字母、数字或下划线开头，只含标识符字符与点、连字符、冒号。 */
    private val KEY_PATTERN = Regex("^[A-Za-z0-9_][A-Za-z0-9_.:\\-]{0,199}$")

    /**
     * 禁止通过工具修改的设置键。
     *
     * 这些键决定调试通道、设备归属、模拟位置与无障碍服务开关，被模型改写会让设备失去
     * 授权前提或绕过用户确认；需要调整时应由用户在系统界面中完成。
     */
    private val FORBIDDEN_KEYS = setOf(
        "adb_enabled",
        "adb_wifi_enabled",
        "adb_port",
        "development_settings_enabled",
        "device_provisioned",
        "user_setup_complete",
        "mock_location",
        "mock_location_app",
        "install_non_market_apps",
        "package_verifier_enable",
        "verifier_verify_adb_installs",
        "accessibility_enabled",
        "enabled_accessibility_services",
        "accessibility_button_target_component",
    )

    /** 禁止修改的键名前缀。 */
    private val FORBIDDEN_PREFIXES = listOf("adb_", "device_policy_")

    /**
     * 校验设置键格式。
     *
     * @param key 设置键
     * @return 拒绝原因，合法时为 null
     * @author Joker.X
     */
    fun formatRejectionReason(key: String): String? = when {
        key.isEmpty() -> "设置键不能为空"
        key.length > MAX_KEY_LENGTH -> "设置键超过 " + MAX_KEY_LENGTH + " 个字符"
        !KEY_PATTERN.matches(key) -> "设置键只能包含字母、数字、下划线、点、连字符与冒号，且不能以连字符开头"
        else -> null
    }

    /**
     * 校验设置的写入键。
     *
     * 在格式校验之外拒绝受保护键：这类键会关闭调试通道、改变设备归属、开放模拟位置或
     * 停用无障碍服务，写入后设备的授权前提不再成立。
     *
     * @param key 设置键
     * @return 拒绝原因，合法时为 null
     * @author Joker.X
     */
    fun writeRejectionReason(key: String): String? {
        formatRejectionReason(key)?.let { reason -> return reason }
        val normalized = key.lowercase()
        if (normalized in FORBIDDEN_KEYS) {
            return "设置键 " + key + " 属于受保护的系统开关，不能通过工具修改"
        }
        if (FORBIDDEN_PREFIXES.any { prefix -> normalized.startsWith(prefix) }) {
            return "设置键 " + key + " 属于受保护的系统开关，不能通过工具修改"
        }
        return null
    }

    /**
     * 校验设置值。
     *
     * @param value 设置值
     * @return 拒绝原因，合法时为 null
     * @author Joker.X
     */
    fun valueRejectionReason(value: String): String? = when {
        value.length > MAX_VALUE_LENGTH -> "设置值超过 " + MAX_VALUE_LENGTH + " 个字符"
        value.any { character -> character == '\u0000' } -> "设置值不能包含 NUL 字符"
        else -> null
    }

    /**
     * 构造读取设置的命令。
     *
     * @param namespace 设置命名空间
     * @param key 设置键
     * @param userId 目标用户
     * @return 系统服务命令
     * @author Joker.X
     */
    fun readCommand(
        namespace: AgentSettingNamespace,
        key: String,
        userId: Int,
    ): AgentPrivilegeCommand.SystemService = AgentPrivilegeCommand.service(
        "settings",
        "get",
        "--user",
        userId.toString(),
        namespace.namespace,
        key,
    )

    /**
     * 构造写入设置的命令。
     *
     * @param namespace 设置命名空间
     * @param key 设置键
     * @param value 设置值
     * @param userId 目标用户
     * @return 系统服务命令
     * @author Joker.X
     */
    fun writeCommand(
        namespace: AgentSettingNamespace,
        key: String,
        value: String,
        userId: Int,
    ): AgentPrivilegeCommand.SystemService = AgentPrivilegeCommand.service(
        "settings",
        "put",
        "--user",
        userId.toString(),
        namespace.namespace,
        key,
        value,
    )

    /**
     * 解析设置读取命令的输出。
     *
     * @param output 命令输出
     * @return 设置值，键不存在、输出被截断或无法判定时为 null
     * @author Joker.X
     */
    fun parseValue(output: AgentPrivilegeOutput): String? {
        if (output.truncated) return null
        val text = output.stdout.removeSuffix("\n").removeSuffix("\r")
        return text.takeUnless { it == "null" }
    }
}
