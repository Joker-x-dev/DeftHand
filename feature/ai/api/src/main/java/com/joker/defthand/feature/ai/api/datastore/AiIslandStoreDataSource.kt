package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.AiIslandConfig

/**
 * AI 灵动岛外观本地数据源。
 *
 * 只负责灵动岛位置与尺寸这组键值的读写，不持有进程内状态，也不做数值归一化
 * （归一化属于业务约束，由状态层负责）。
 *
 * @author Joker.X
 */
interface AiIslandStoreDataSource {

    /**
     * 读取已保存的灵动岛外观。
     *
     * 单个键缺失时取对应默认值；挖孔位置数值越界时回退到默认位置。
     *
     * @return 灵动岛外观配置
     * @author Joker.X
     */
    suspend fun readConfig(): AiIslandConfig

    /**
     * 保存灵动岛外观。
     *
     * @param config 灵动岛外观配置
     * @author Joker.X
     */
    suspend fun writeConfig(config: AiIslandConfig)
}
