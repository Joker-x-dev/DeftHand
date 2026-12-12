package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put

/**
 * 查询设备状态工具执行器。
 *
 * 直接读取电池、内存、存储、系统版本与开机时长，不依赖特权通道；所有读取失败都以空值
 * 表达，不返回猜测值。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class DeviceStatusToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 查询设备状态。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val status = facts.deviceStatus()
        return AgentToolOutcome.success {
            put("manufacturer", status.manufacturer)
            put("model", status.model)
            put("android_version", status.androidVersion)
            put("sdk", status.sdk)
            put("security_patch", status.securityPatch)
            put("uptime_ms", status.uptimeMillis)
            put("battery_percent", status.batteryPercent)
            put("charging", status.charging)
            put("memory_available_bytes", status.memoryAvailableBytes)
            put("memory_total_bytes", status.memoryTotalBytes)
            put("storage_available_bytes", status.storageAvailableBytes)
            put("storage_total_bytes", status.storageTotalBytes)
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "device_status"
    }
}
