package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfileEntries
import com.joker.defthand.feature.ai.api.repository.SubagentProfileRepository

/**
 * 子代理档案本地存储数据源。
 *
 * 接口位于 api 层以便 impl 层注入；实现类在本模块内提供，其他模块仍只通过
 * `SubagentProfileRepository` 访问。存储格式为单键 JSON 文本，内容缺失或损坏时返回 null，
 * 由仓库回落到空集合；写入与清除以 [Result] 返回失败，不向调用方抛异常。
 *
 * 档案只包含用户填写的名称、说明与工具筛选，不含凭据与设备数据，与供应商配置同库明文保存。
 *
 * @author Joker.X
 */
interface SubagentProfileStoreDataSource {

    /**
     * 读取已保存的档案集合。
     *
     * @return 已保存集合，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readEntries(): SubagentProfileEntries?

    /**
     * 保存档案集合。
     *
     * @param entries 档案集合
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeEntries(entries: SubagentProfileEntries): Result<Unit>

    /**
     * 清除已保存的档案集合。
     *
     * @return 清除结果
     * @author Joker.X
     */
    suspend fun clearEntries(): Result<Unit>
}
