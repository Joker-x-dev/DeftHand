package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put
import kotlin.math.round
import kotlin.math.roundToInt
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 当前位置读取工具执行器。
 *
 * 只读取系统已有的最近位置，不主动唤起 GPS；缺少定位权限或定位关闭时返回明确原因码，
 * 不返回伪造坐标。坐标属于个人敏感数据，结果标记为敏感。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class GetCurrentLocationToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 读取当前位置。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        return when (val sample = facts.latestLocation()) {
            is AgentLocationSample.Available -> AgentToolOutcome.success(sensitive = true) {
                put("status", STATUS_AVAILABLE)
                put("latitude", round(sample.latitude * COORDINATE_SCALE) / COORDINATE_SCALE)
                put("longitude", round(sample.longitude * COORDINATE_SCALE) / COORDINATE_SCALE)
                put("accuracy_m", sample.accuracyMeters?.roundToInt())
                put("age_s", sample.ageMillis / 1_000L)
            }

            is AgentLocationSample.Unavailable -> AgentToolOutcome.failure(
                code = when (sample.status) {
                    STATUS_PERMISSION_DENIED -> AgentToolErrorCodes.LOCATION_PERMISSION_REQUIRED
                    STATUS_LOCATION_DISABLED -> AgentToolErrorCodes.LOCATION_DISABLED
                    else -> AgentToolErrorCodes.STATE_UNAVAILABLE
                },
                message = when (sample.status) {
                    STATUS_PERMISSION_DENIED ->
                        "缺少定位权限，无法读取位置；引导用户在权限中心授予精确定位后重试。"

                    STATUS_LOCATION_DISABLED ->
                        "系统定位开关已关闭；引导用户在快捷设置或系统设置中开启定位后重试。"

                    else -> "暂时读不到可用的最近位置；稍后重试，或让用户确认定位服务是否可用。"
                },
            ) {
                put("status", sample.status)
            }
        }
    }

    /** 工具名、状态值与坐标精度。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_current_location"

        /** 可用状态。 */
        const val STATUS_AVAILABLE = "available"

        /** 缺少定位权限。 */
        private const val STATUS_PERMISSION_DENIED = "permission_denied"

        /** 定位开关关闭。 */
        private const val STATUS_LOCATION_DISABLED = "location_disabled"

        /** 坐标取整倍数。 */
        private const val COORDINATE_SCALE = 100_000.0
    }
}
