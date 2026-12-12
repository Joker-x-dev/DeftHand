package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfigEntries
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository

/**
 * 模型供应商配置本地存储数据源。
 *
 * 接口位于 api 层以便 impl 层的仓库实现注入；实现类在本模块内绑定，其他模块仍只通过
 * `AiProviderConfigRepository` 访问。存储格式为单键 JSON 文本，保存「配置列表 + 当前选中项」，
 * 内容缺失或损坏时返回 null，由仓库回落到空集合；写入与清除以 `kotlin.Result` 返回失败，
 * 不向调用方抛异常。
 *
 * 旧版本以单条配置对象保存同一存储键，读取该内容会解码为空集合，按未配置处理，不做迁移。
 *
 * 安全边界：存储使用 MMKV 默认实例（明文、未启用加密），API Key 与普通配置同库保存，保护
 * 依赖 Android 应用沙箱、设备锁屏与系统备份策略。加密存储的目标形态是以设备密钥派生密钥后
 * 使用 MMKV 加密实例；切换实现时保持本接口与存储键不变以迁移历史数据。任何日志、异常信息与
 * 崩溃报告都不得输出 API Key 与完整配置 JSON。
 *
 * @author Joker.X
 */
interface AiProviderConfigStoreDataSource {

    /**
     * 读取已保存的配置集合。
     *
     * @return 已保存配置集合，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readEntries(): AiProviderConfigEntries?

    /**
     * 保存配置集合。
     *
     * @param entries 配置集合
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeEntries(entries: AiProviderConfigEntries): Result<Unit>

    /**
     * 清除已保存的配置集合。
     *
     * @return 清除结果
     * @author Joker.X
     */
    suspend fun clearEntries(): Result<Unit>
}
