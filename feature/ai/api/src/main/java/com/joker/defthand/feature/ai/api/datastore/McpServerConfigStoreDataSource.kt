package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import com.joker.defthand.feature.ai.api.repository.McpServerRepository

/**
 * MCP 服务器配置本地存储数据源。
 *
 * 接口位于 api 层以便 impl 层注入；实现类在本模块内提供，其他模块仍只通过
 * `McpServerRepository` 访问。存储格式为单键 JSON 文本，内容缺失或损坏时返回 null，
 * 由仓库回落到空集合；写入与清除以 [Result] 返回失败，不向调用方抛异常。
 *
 * 安全边界：存储使用 MMKV 默认实例（明文、未启用加密），Bearer Token 与普通配置同库保存，
 * 保护依赖 Android 应用沙箱、设备锁屏与系统备份策略。任何日志、异常信息与崩溃报告都不得
 * 输出 Token 与完整配置 JSON。
 *
 * @author Joker.X
 */
interface McpServerConfigStoreDataSource {

    /**
     * 读取已保存的服务器集合。
     *
     * @return 已保存配置集合，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readEntries(): McpServerConfigEntries?

    /**
     * 保存服务器集合。
     *
     * @param entries 配置集合
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeEntries(entries: McpServerConfigEntries): Result<Unit>

    /**
     * 清除已保存的服务器集合。
     *
     * @return 清除结果
     * @author Joker.X
     */
    suspend fun clearEntries(): Result<Unit>
}
