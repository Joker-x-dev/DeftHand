package com.joker.defthand.feature.record.api.datastore

import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.model.RecordMacro

/**
 * 录制宏本地数据源。
 *
 * 只负责宏、分类与两个开关的键值持久化，不持有进程内状态，也不处理录制业务。
 *
 * 宏列表以 JSON 文本写入，读取失败时回退为空列表但会置「不可读」标记：
 * [writeMacros] 在该标记存在且要写入空列表时跳过，避免一份脏数据把用户已录的宏清空。
 * 该保护由数据源自身承担，调用方无需感知。
 *
 * @author Joker.X
 */
interface RecordMacroStoreDataSource {

    /**
     * 读取全部宏。
     *
     * @return 宏列表，无数据或解析失败时为空列表
     * @author Joker.X
     */
    suspend fun readMacros(): List<RecordMacro>

    /**
     * 保存全部宏。
     *
     * @param macros 宏列表
     * @author Joker.X
     */
    suspend fun writeMacros(macros: List<RecordMacro>)

    /**
     * 读取用户自建分类。
     *
     * @return 分类列表，无数据或解析失败时为空列表
     * @author Joker.X
     */
    suspend fun readCategories(): List<RecordCategory>

    /**
     * 保存用户自建分类。
     *
     * @param categories 分类列表
     * @author Joker.X
     */
    suspend fun writeCategories(categories: List<RecordCategory>)

    /**
     * 读取上次选中的宏标识。
     *
     * @return 宏标识，未记录时为 null
     * @author Joker.X
     */
    suspend fun readSelectedMacroId(): String?

    /**
     * 保存上次选中的宏标识。
     *
     * @param id 宏标识，为空表示未选中
     * @author Joker.X
     */
    suspend fun writeSelectedMacroId(id: String?)

    /**
     * 读取录制服务开关。
     *
     * @return 是否开启录制服务
     * @author Joker.X
     */
    suspend fun readServiceEnabled(): Boolean

    /**
     * 保存录制服务开关。
     *
     * @param enabled 是否开启录制服务
     * @author Joker.X
     */
    suspend fun writeServiceEnabled(enabled: Boolean)

    /**
     * 读取悬浮键总开关。
     *
     * @return 是否显示悬浮键，未保存时默认为显示
     * @author Joker.X
     */
    suspend fun readKeysVisible(): Boolean

    /**
     * 保存悬浮键总开关。
     *
     * @param visible 是否显示悬浮键
     * @author Joker.X
     */
    suspend fun writeKeysVisible(visible: Boolean)
}
