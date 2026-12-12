package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 工具执行失败原因码。
 *
 * 原因码随失败结果回填给模型，供模型区分「参数写错」「观察过期」「设备能力缺失」等不同处置；
 * 取值稳定，不承载实现细节与异常文本。
 *
 * @author Joker.X
 */
internal object AgentToolErrorCodes {

    /** 工具名未在需求注册表登记。 */
    const val UNKNOWN_TOOL = "UNKNOWN_TOOL"

    /** 工具已在需求注册表登记，但执行层尚未接入。 */
    const val TOOL_NOT_IMPLEMENTED = "TOOL_NOT_IMPLEMENTED"

    /** 参数 JSON 无法按工具 Schema 解码。 */
    const val INVALID_ARGUMENTS = "INVALID_ARGUMENTS"

    /** 无障碍通道未连接。 */
    const val ACCESSIBILITY_UNAVAILABLE = "ACCESSIBILITY_UNAVAILABLE"

    /** 无障碍通道已连接，但当前窗口不可读，通常为授权被系统收回或窗口受保护。 */
    const val ACCESSIBILITY_PERMISSION_DENIED = "ACCESSIBILITY_PERMISSION_DENIED"

    /** 当前界面没有可用的 UI 节点，也没有可识别的文字与截图。 */
    const val NO_SCREEN_ELEMENTS = "NO_SCREEN_ELEMENTS"

    /** 屏幕采集过程失败，无法得到界面内容。 */
    const val SCREEN_CAPTURE_FAILED = "SCREEN_CAPTURE_FAILED"

    /** 读不到屏幕尺寸，坐标无法换算。 */
    const val SCREEN_GEOMETRY_UNAVAILABLE = "SCREEN_GEOMETRY_UNAVAILABLE"

    /** 需要截图坐标空间，但没有携带截图尺寸的观察快照。 */
    const val SCREENSHOT_GEOMETRY_UNAVAILABLE = "SCREENSHOT_GEOMETRY_UNAVAILABLE"

    /** observation_id 对应的观察快照不存在。 */
    const val OBSERVATION_MISSING = "OBSERVATION_MISSING"

    /** 观察快照超过有效时长，或当前界面已与快照不一致。 */
    const val OBSERVATION_EXPIRED = "OBSERVATION_EXPIRED"

    /** 快照中不存在该编号的节点，或节点范围无效。 */
    const val NODE_NOT_FOUND = "NODE_NOT_FOUND"

    /** 节点存在但不支持所需交互，例如目标不是输入框。 */
    const val NODE_INVALID = "NODE_INVALID"

    /** 执行前校验判定目标已消失或不可用。 */
    const val TARGET_LOST = "TARGET_LOST"

    /** 手势、全局动作或输入动作被系统拒绝。 */
    const val ACTION_FAILED = "ACTION_FAILED"

    /** 没有可写入文本的输入框。 */
    const val TEXT_INPUT_UNAVAILABLE = "TEXT_INPUT_UNAVAILABLE"

    /** 剪贴板读取或写入失败。 */
    const val CLIPBOARD_UNAVAILABLE = "CLIPBOARD_UNAVAILABLE"

    /** 等待条件在超时时间内未满足。 */
    const val WAIT_TIMEOUT = "WAIT_TIMEOUT"

    /** 执行器内部异常，仅暴露异常类型。 */
    const val TOOL_EXECUTION_FAILED = "TOOL_EXECUTION_FAILED"

    /** 路径解析到允许目录之外，或包含沙箱无法解析的片段。 */
    const val PATH_OUTSIDE_SANDBOX = "PATH_OUTSIDE_SANDBOX"

    /** 路径本身非法，例如包含空字符、URI 或空路径。 */
    const val INVALID_PATH = "INVALID_PATH"

    /** 目标存在但不是普通文件，例如把目录当作文件读写。 */
    const val NOT_REGULAR_FILE = "NOT_REGULAR_FILE"

    /** 目标存在但不是目录。 */
    const val NOT_DIRECTORY = "NOT_DIRECTORY"

    /** 目标文件或目录不存在。 */
    const val FILE_NOT_FOUND = "FILE_NOT_FOUND"

    /** 文件系统拒绝访问。 */
    const val FILE_ACCESS_DENIED = "FILE_ACCESS_DENIED"

    /** 文件在操作期间被其他写入方改动。 */
    const val FILE_CHANGED = "FILE_CHANGED"

    /** 文件读写失败。 */
    const val FILE_IO_ERROR = "FILE_IO_ERROR"

    /** 内容包含二进制字节，不能按文本处理。 */
    const val BINARY_FILE = "BINARY_FILE"

    /** 内容不是有效 UTF-8 文本，或字节位置落在字符中间。 */
    const val NOT_UTF8_TEXT = "NOT_UTF8_TEXT"

    /** 字节预算不足以读取一个完整字符。 */
    const val READ_LIMIT_TOO_SMALL = "READ_LIMIT_TOO_SMALL"

    /** 文件体积超过当前工具的处理上限。 */
    const val FILE_TOO_LARGE = "FILE_TOO_LARGE"

    /** 单次写入内容超过大小上限。 */
    const val CONTENT_TOO_LARGE = "CONTENT_TOO_LARGE"

    /** 精确替换的旧文本为空。 */
    const val EMPTY_MATCH = "EMPTY_MATCH"

    /** 精确替换命中多处且未声明替换全部。 */
    const val AMBIGUOUS_MATCH = "AMBIGUOUS_MATCH"

    /** 精确替换未命中旧文本。 */
    const val MATCH_NOT_FOUND = "MATCH_NOT_FOUND"

    /** 目录或文件在分页、检索期间变化，游标失效。 */
    const val STALE_CURSOR = "STALE_CURSOR"

    /** 游标长度超过 Schema 上限。 */
    const val CURSOR_LIMIT = "CURSOR_LIMIT"

    /** 检索词为空、过长或包含换行。 */
    const val INVALID_QUERY = "INVALID_QUERY"

    /** 请求的执行环境不在当前执行层支持范围。 */
    const val ENVIRONMENT_UNSUPPORTED = "ENVIRONMENT_UNSUPPORTED"

    /** 图片路径或引用不被允许。 */
    const val IMAGE_PATH_DENIED = "IMAGE_PATH_DENIED"

    /** 图片读取未获授权。 */
    const val IMAGE_ACCESS_DENIED = "IMAGE_ACCESS_DENIED"

    /** 图片体积超过视觉附件上限。 */
    const val IMAGE_TOO_LARGE = "IMAGE_TOO_LARGE"

    /** 文件不是可识别的图片。 */
    const val IMAGE_UNSUPPORTED = "IMAGE_UNSUPPORTED"

    /** 图片当前不可读。 */
    const val IMAGE_UNAVAILABLE = "IMAGE_UNAVAILABLE"

    /** 记忆读取失败。 */
    const val MEMORY_READ_FAILED = "MEMORY_READ_FAILED"

    /** 记忆写入失败。 */
    const val MEMORY_WRITE_FAILED = "MEMORY_WRITE_FAILED"

    /** 记忆内容超过字节上限。 */
    const val MEMORY_TOO_LARGE = "MEMORY_TOO_LARGE"

    /** 记忆行数超过上限。 */
    const val MEMORY_LINE_LIMIT = "MEMORY_LINE_LIMIT"

    /** 记忆作用域数量超过上限。 */
    const val MEMORY_SCOPE_LIMIT = "MEMORY_SCOPE_LIMIT"

    /** 替换行范围非法。 */
    const val MEMORY_RANGE_INVALID = "MEMORY_RANGE_INVALID"

    /** 记忆版本与最近一次读取或写入不一致。 */
    const val MEMORY_REVISION_CONFLICT = "MEMORY_REVISION_CONFLICT"

    /** 单次写入的记忆内容超过字符上限。 */
    const val MEMORY_CONTENT_TOO_LARGE = "MEMORY_CONTENT_TOO_LARGE"
    /** 特权通道未连接，需要先启动 Shizuku、无线调试或 Root 特权服务。 */
    const val PRIVILEGE_UNAVAILABLE = "PRIVILEGE_UNAVAILABLE"

    /** 特权通道已连接，但执行身份被系统拒绝。 */
    const val PRIVILEGE_PERMISSION_DENIED = "PRIVILEGE_PERMISSION_DENIED"

    /** 工具只支持应用所属用户，请求涉及其他 Android 用户。 */
    const val USER_SCOPE_UNSUPPORTED = "USER_SCOPE_UNSUPPORTED"

    /** 当前系统或设备不提供该能力。 */
    const val DEVICE_UNSUPPORTED = "DEVICE_UNSUPPORTED"

    /** 命令已提交，但读回值与目标值不一致。 */
    const val STATE_CHANGE_UNCONFIRMED = "STATE_CHANGE_UNCONFIRMED"

    /** 无法读取目标状态，写操作未执行或结果无法确认。 */
    const val STATE_UNAVAILABLE = "STATE_UNAVAILABLE"

    /** 目标应用未安装，或应用显示名无法解析为包名。 */
    const val APP_NOT_FOUND = "APP_NOT_FOUND"

    /** 目标应用已安装但没有可启动界面。 */
    const val APP_LAUNCH_UNAVAILABLE = "APP_LAUNCH_UNAVAILABLE"

    /** 目标为本应用自身，不执行启动。 */
    const val APP_SELF_TARGET = "APP_SELF_TARGET"

    /** 系统拒绝应用启动请求。 */
    const val APP_LAUNCH_REJECTED = "APP_LAUNCH_REJECTED"

    /** 需要后台虚拟屏，但当前没有可用会话。 */
    const val VIRTUAL_DISPLAY_UNAVAILABLE = "VIRTUAL_DISPLAY_UNAVAILABLE"

    /** URI scheme 缺失或被禁止交给外部应用。 */
    const val URI_SCHEME_UNSUPPORTED = "URI_SCHEME_UNSUPPORTED"

    /** 没有应用声明可以处理该 URI。 */
    const val URI_UNHANDLED = "URI_UNHANDLED"

    /** 系统拒绝打开 URI 请求。 */
    const val URI_OPEN_REJECTED = "URI_OPEN_REJECTED"

    /** 网页地址为空、过长、包含控制字符、缺少 scheme 或 scheme 不是 http/https。 */
    const val WEB_INVALID_URL = "WEB_INVALID_URL"

    /** 网页请求超时。 */
    const val WEB_TIMEOUT = "WEB_TIMEOUT"

    /** 网页请求网络层失败，通常是网络不可用、证书或 DNS 问题。 */
    const val WEB_NETWORK_ERROR = "WEB_NETWORK_ERROR"

    /** 网页返回非 2xx 状态码。 */
    const val WEB_HTTP_ERROR = "WEB_HTTP_ERROR"

    /** 网页拒绝访问，通常为 401/403。 */
    const val WEB_ACCESS_DENIED = "WEB_ACCESS_DENIED"

    /** 网页不存在，通常为 404。 */
    const val WEB_NOT_FOUND = "WEB_NOT_FOUND"

    /** 网页或搜索服务限流，通常为 429。 */
    const val WEB_RATE_LIMITED = "WEB_RATE_LIMITED"

    /** 重定向次数超过上限。 */
    const val WEB_REDIRECT_LIMIT = "WEB_REDIRECT_LIMIT"

    /** 重定向地址缺失或非法。 */
    const val WEB_REDIRECT_INVALID = "WEB_REDIRECT_INVALID"

    /** 响应体积超过抓取上限。 */
    const val WEB_RESPONSE_TOO_LARGE = "WEB_RESPONSE_TOO_LARGE"

    /** 响应内容是二进制文件，不能作为网页正文读取。 */
    const val WEB_BINARY_CONTENT = "WEB_BINARY_CONTENT"

    /** 响应内容类型不是可读取的文本网页。 */
    const val WEB_UNSUPPORTED_CONTENT_TYPE = "WEB_UNSUPPORTED_CONTENT_TYPE"

    /** 响应字符编码无法解码。 */
    const val WEB_DECODE_FAILED = "WEB_DECODE_FAILED"

    /** 页面没有可提取的正文。 */
    const val WEB_EMPTY_CONTENT = "WEB_EMPTY_CONTENT"

    /** document_id 对应的网页快照已失效。 */
    const val WEB_DOCUMENT_EXPIRED = "WEB_DOCUMENT_EXPIRED"

    /** 正文分页范围非法。 */
    const val WEB_CONTENT_RANGE_INVALID = "WEB_CONTENT_RANGE_INVALID"

    /** 搜索页返回的内容无法解析为结果列表。 */
    const val WEB_SEARCH_PARSE_FAILED = "WEB_SEARCH_PARSE_FAILED"

    /** 搜索页要求人工验证，无法自动解析结果。 */
    const val WEB_SEARCH_CHALLENGE = "WEB_SEARCH_CHALLENGE"

    /** 搜索页因请求过多而限流。 */
    const val WEB_SEARCH_RATE_LIMITED = "WEB_SEARCH_RATE_LIMITED"

    /** 搜索页响应超过解析大小上限。 */
    const val WEB_SEARCH_RESPONSE_TOO_LARGE = "WEB_SEARCH_RESPONSE_TOO_LARGE"

    /** 网页正文或文本为空。 */
    const val BROWSER_NO_PAGE = "BROWSER_NO_PAGE"

    /** 浏览器页面导航超时。 */
    const val BROWSER_NAVIGATION_TIMEOUT = "BROWSER_NAVIGATION_TIMEOUT"

    /** 浏览器脚本执行失败或返回值格式无效。 */
    const val BROWSER_SCRIPT_FAILED = "BROWSER_SCRIPT_FAILED"

    /** 浏览器脚本没有在限定时间内返回。 */
    const val BROWSER_SCRIPT_TIMEOUT = "BROWSER_SCRIPT_TIMEOUT"

    /** 浏览器操作已取消。 */
    const val BROWSER_CANCELLED = "BROWSER_CANCELLED"

    /** 浏览器会话已关闭。 */
    const val BROWSER_SESSION_CLOSED = "BROWSER_SESSION_CLOSED"

    /** 浏览器主框架返回 HTTP 错误状态。 */
    const val BROWSER_HTTP_ERROR = "BROWSER_HTTP_ERROR"

    /** 网页元素未找到。 */
    const val BROWSER_TARGET_NOT_FOUND = "BROWSER_TARGET_NOT_FOUND"

    /** 网页元素不可见或不可操作。 */
    const val BROWSER_TARGET_UNAVAILABLE = "BROWSER_TARGET_UNAVAILABLE"

    /** 网页元素不能输入文本。 */
    const val BROWSER_TARGET_NOT_EDITABLE = "BROWSER_TARGET_NOT_EDITABLE"

    /** 当前页面没有可用的前进或后退记录。 */
    const val BROWSER_HISTORY_UNAVAILABLE = "BROWSER_HISTORY_UNAVAILABLE"

    /** 等待的网页元素在超时时间内没有出现。 */
    const val BROWSER_ELEMENT_NOT_FOUND = "BROWSER_ELEMENT_NOT_FOUND"

    /** 系统没有可处理该请求的时钟应用。 */
    const val CLOCK_APP_UNAVAILABLE = "CLOCK_APP_UNAVAILABLE"

    /** 已打开时钟页面，创建动作需要用户手动确认。 */
    const val CLOCK_UI_FALLBACK = "CLOCK_UI_FALLBACK"

    /** 系统拒绝时钟写入请求。 */
    const val CLOCK_ACTION_REJECTED = "CLOCK_ACTION_REJECTED"

    /** 无法读取系统时钟应用数据。 */
    const val CLOCK_DATA_UNAVAILABLE = "CLOCK_DATA_UNAVAILABLE"

    /** 系统拒绝读取时钟应用数据。 */
    const val CLOCK_DATA_PERMISSION_DENIED = "CLOCK_DATA_PERMISSION_DENIED"

    /** 技能未安装或引用无法解析。 */
    const val SKILL_NOT_FOUND = "SKILL_NOT_FOUND"

    /** 技能目录内不存在该资源。 */
    const val SKILL_RESOURCE_NOT_FOUND = "SKILL_RESOURCE_NOT_FOUND"

    /** 资源路径越出技能目录。 */
    const val SKILL_RESOURCE_OUTSIDE_ROOT = "SKILL_RESOURCE_OUTSIDE_ROOT"

    /** 技能资源不是 UTF-8 文本。 */
    const val SKILL_RESOURCE_BINARY = "SKILL_RESOURCE_BINARY"

    /** 技能资源超过单次读取上限。 */
    const val SKILL_RESOURCE_TOO_LARGE = "SKILL_RESOURCE_TOO_LARGE"

    /** 技能正文或资源读取失败。 */
    const val SKILL_RESOURCE_UNAVAILABLE = "SKILL_RESOURCE_UNAVAILABLE"

    /** 缺少通知访问权限。 */
    const val NOTIFICATION_ACCESS_REQUIRED = "NOTIFICATION_ACCESS_REQUIRED"

    /** 缺少应用使用情况访问权限。 */
    const val APP_USAGE_ACCESS_REQUIRED = "APP_USAGE_ACCESS_REQUIRED"

    /** 缺少定位权限。 */
    const val LOCATION_PERMISSION_REQUIRED = "LOCATION_PERMISSION_REQUIRED"

    /** 技能安装失败。 */
    const val SKILL_INSTALL_FAILED = "SKILL_INSTALL_FAILED"

    /** 所需的后端数据源尚未接入，例如 Health Connect。 */
    const val BACKEND_NOT_AVAILABLE = "BACKEND_NOT_AVAILABLE"

    /** 系统定位开关已关闭。 */
    const val LOCATION_DISABLED = "LOCATION_DISABLED"
}
