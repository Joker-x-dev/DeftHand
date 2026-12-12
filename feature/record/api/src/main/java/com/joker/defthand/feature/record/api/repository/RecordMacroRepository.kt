package com.joker.defthand.feature.record.api.repository

import com.joker.defthand.feature.record.api.datastore.RecordMacroStoreDataSource
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.model.RecordMacro
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 录制宏仓库。
 *
 * 收敛宏、分类与录制开关的持久化入口，供 `RecordMacroState` 水合与写回。
 * 宏列表的脏数据保护由数据源承担，本层只做语义命名。
 *
 * @param recordMacroStoreDataSource 录制宏本地数据源
 * @author Joker.X
 */
@Singleton
class RecordMacroRepository @Inject internal constructor(
    private val recordMacroStoreDataSource: RecordMacroStoreDataSource,
) {

    /**
     * 读取全部宏。
     *
     * @return 宏列表，无数据或解析失败时为空列表
     * @author Joker.X
     */
    suspend fun getMacros(): List<RecordMacro> = recordMacroStoreDataSource.readMacros()

    /**
     * 保存全部宏。
     *
     * @param macros 宏列表
     * @author Joker.X
     */
    suspend fun saveMacros(macros: List<RecordMacro>) {
        recordMacroStoreDataSource.writeMacros(macros)
    }

    /**
     * 读取用户自建分类。
     *
     * @return 分类列表
     * @author Joker.X
     */
    suspend fun getCategories(): List<RecordCategory> = recordMacroStoreDataSource.readCategories()

    /**
     * 保存用户自建分类。
     *
     * @param categories 分类列表
     * @author Joker.X
     */
    suspend fun saveCategories(categories: List<RecordCategory>) {
        recordMacroStoreDataSource.writeCategories(categories)
    }

    /**
     * 读取上次选中的宏标识。
     *
     * @return 宏标识，未记录时为 null
     * @author Joker.X
     */
    suspend fun getSelectedMacroId(): String? = recordMacroStoreDataSource.readSelectedMacroId()

    /**
     * 保存上次选中的宏标识。
     *
     * @param id 宏标识，为空表示未选中
     * @author Joker.X
     */
    suspend fun saveSelectedMacroId(id: String?) {
        recordMacroStoreDataSource.writeSelectedMacroId(id)
    }

    /**
     * 读取录制服务开关。
     *
     * @return 是否开启录制服务
     * @author Joker.X
     */
    suspend fun isServiceEnabled(): Boolean = recordMacroStoreDataSource.readServiceEnabled()

    /**
     * 保存录制服务开关。
     *
     * @param enabled 是否开启录制服务
     * @author Joker.X
     */
    suspend fun saveServiceEnabled(enabled: Boolean) {
        recordMacroStoreDataSource.writeServiceEnabled(enabled)
    }

    /**
     * 读取悬浮键总开关。
     *
     * @return 是否显示悬浮键
     * @author Joker.X
     */
    suspend fun isKeysVisible(): Boolean = recordMacroStoreDataSource.readKeysVisible()

    /**
     * 保存悬浮键总开关。
     *
     * @param visible 是否显示悬浮键
     * @author Joker.X
     */
    suspend fun saveKeysVisible(visible: Boolean) {
        recordMacroStoreDataSource.writeKeysVisible(visible)
    }
}
