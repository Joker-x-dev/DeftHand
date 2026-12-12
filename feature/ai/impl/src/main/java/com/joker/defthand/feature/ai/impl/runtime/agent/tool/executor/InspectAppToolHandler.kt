package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * inspect_app 工具参数。
 *
 * @param packageName 精确包名
 * @param userId 目标 Android 用户，省略表示应用所属用户
 * @param permissionOffset 请求权限列表起始索引
 * @param permissionLimit 最多返回的权限数量
 * @author Joker.X
 */
@Serializable
internal data class InspectAppArguments(
    @SerialName("package_name")
    val packageName: String,
    @SerialName("user_id")
    val userId: Int? = null,
    @SerialName("permission_offset")
    val permissionOffset: Int = 0,
    @SerialName("permission_limit")
    val permissionLimit: Int = InspectAppToolHandler.DEFAULT_PERMISSION_LIMIT,
)

/**
 * 查询应用信息工具执行器。
 *
 * 包信息经当前用户的包管理器读取，不要求应用具有桌面入口；请求权限按偏移与数量分页，
 * 避免一次返回全部权限占满上下文。查询失败按「未安装」「可见性限制」「读取被拒绝」区分。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class InspectAppToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<InspectAppArguments>(
    name = NAME,
    argumentsSerializer = InspectAppArguments.serializer(),
) {

    /**
     * 查询应用信息。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: InspectAppArguments): AgentToolOutcome {
        val userId = AgentDeviceUserScope.resolve(arguments.userId, facts.currentUserId())
            ?: return AgentDeviceUserScope.scopeFailure(arguments.userId)
        AgentPackagePolicy.formatRejectionReason(arguments.packageName)?.let { reason ->
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, reason)
        }
        if (arguments.permissionOffset < 0) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "permission_offset 不能为负数。",
            )
        }
        if (arguments.permissionLimit !in 1..MAX_PERMISSION_LIMIT) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "permission_limit 必须在 1 到 " + MAX_PERMISSION_LIMIT + " 之间。",
            )
        }
        return when (
            val inspection = facts.inspectApp(
                packageName = arguments.packageName,
                permissionOffset = arguments.permissionOffset,
                permissionLimit = arguments.permissionLimit,
            )
        ) {
            is AgentAppInspection.Found -> present(inspection, userId)
            AgentAppInspection.NotFound -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "当前用户未安装包名 " + arguments.packageName + "。",
            ) {
                put("package_name", arguments.packageName)
                put("user_id", userId)
            }

            AgentAppInspection.VisibilityDenied -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "包可见性限制阻止查询；该应用可能未安装，或该包不在可见范围内。",
            ) {
                put("package_name", arguments.packageName)
                put("user_id", userId)
            }

            AgentAppInspection.AccessDenied -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "系统拒绝读取该应用信息；确认包可见性与系统权限后重试。",
            ) {
                put("package_name", arguments.packageName)
                put("user_id", userId)
            }
        }
    }

    /**
     * 构造应用信息载荷。
     *
     * @param inspection 查询结果
     * @param userId 生效用户
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun present(inspection: AgentAppInspection.Found, userId: Int): AgentToolOutcome =
        AgentToolOutcome.success {
            put("package_name", inspection.packageName)
            put("user_id", userId)
            put("scope", "app_user")
            put("source", SOURCE_PACKAGE_MANAGER)
            put("version_name", inspection.versionName)
            put("version_name_truncated", inspection.versionNameTruncated)
            put("version_code", inspection.versionCode)
            put("uid", inspection.uid)
            put("enabled", inspection.enabled)
            put("stopped", inspection.stopped)
            put("system_app", inspection.systemApp)
            put("source_path", inspection.sourcePath)
            put(
                "split_source_paths",
                buildJsonArray { inspection.splitSourcePaths.forEach { path -> add(path) } },
            )
            put("split_paths_truncated", inspection.splitPathsTruncated)
            put("first_install_time_ms", inspection.firstInstallTimeMillis)
            put("last_update_time_ms", inspection.lastUpdateTimeMillis)
            put("install_source", inspection.installSource.toJson())
            put(
                "permissions",
                buildJsonArray {
                    inspection.permissions.forEach { permission ->
                        add(
                            buildJsonObject {
                                put("name", permission.name)
                                put("name_truncated", permission.nameTruncated)
                                put("granted", permission.granted)
                            },
                        )
                    }
                },
            )
            put("permission_total", inspection.permissionTotal)
            put("permission_offset", inspection.permissionOffset)
            put("permission_count", inspection.permissions.size)
            put("has_more", inspection.hasMore)
            put(
                "next_permission_offset",
                if (inspection.hasMore) {
                    inspection.permissionOffset + inspection.permissions.size
                } else {
                    null
                },
            )
        }

    /**
     * 构造安装来源 JSON。
     *
     * @return 安装来源
     * @author Joker.X
     */
    private fun AgentInstallSource.toJson() = buildJsonObject {
        put("available", available)
        put("installing_package", installingPackage)
        put("initiating_package", initiatingPackage)
        put("originating_package", originatingPackage)
        put("code", code)
    }

    /** 工具名与查询约束。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "inspect_app"

        /** 结果来源。 */
        const val SOURCE_PACKAGE_MANAGER = "package_manager"

        /** 默认返回权限数量。 */
        const val DEFAULT_PERMISSION_LIMIT = 100

        /** 单次返回权限数量上限。 */
        const val MAX_PERMISSION_LIMIT = 200
    }
}
