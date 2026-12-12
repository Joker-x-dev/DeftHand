package com.joker.defthand.feature.launch.api.datastore

/**
 * 启动流程本地数据源
 *
 * 只负责引导页展示标记的读写，不持有进程内状态；标记仅决定引导页是否还需要出现。
 *
 * @author Joker.X
 */
interface LaunchStoreDataSource {

    /**
     * 读取引导页是否已展示
     *
     * @return 已展示返回 true，未保存时为 false
     * @author Joker.X
     */
    suspend fun readGuideShown(): Boolean

    /**
     * 保存引导页已展示标记
     *
     * @author Joker.X
     */
    suspend fun writeGuideShown()
}
