package com.joker.defthand.feature.rule.api.file

import android.net.Uri
import com.joker.defthand.feature.rule.api.model.RawSubscription

/**
 * 订阅文件数据源契约。
 *
 * 只负责订阅正文的文件读写，订阅索引由数据库数据源承担。
 *
 * @author Joker.X
 */
interface SubscriptionFileDataSource {

    /**
     * 读取订阅文件。
     *
     * @param id 订阅 ID
     * @return 订阅数据，文件不存在时返回 null
     * @author Joker.X
     */
    fun read(id: Long): RawSubscription?

    /**
     * 写入订阅文件。
     *
     * @param subscription 订阅数据
     * @author Joker.X
     */
    fun write(subscription: RawSubscription)

    /**
     * 删除订阅文件。
     *
     * @param id 订阅 ID
     * @author Joker.X
     */
    fun delete(id: Long)

    /**
     * 判断订阅文件是否存在。
     *
     * @param id 订阅 ID
     * @return 文件存在返回 true
     * @author Joker.X
     */
    fun exists(id: Long): Boolean

    /**
     * 读取外部选择文件的文本内容。
     *
     * @param uri 文件选择器返回的文件地址
     * @return 文件文本内容
     * @throws IllegalArgumentException 文件无法读取时抛出
     * @author Joker.X
     */
    fun readText(uri: Uri): String
}
