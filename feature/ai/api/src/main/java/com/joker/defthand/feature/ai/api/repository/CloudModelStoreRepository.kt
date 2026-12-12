package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.CloudModel
import com.joker.defthand.feature.ai.api.database.AiCloudModelDataSource
import com.joker.defthand.core.state.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 云端模型仓库（库驱动）。
 *
 * 唯一的存储来源是本地数据库表；内存里的 [models] 由表的 `Flow` 实时同步，
 * 供引擎等需要同步读取当前模型的场景使用。
 *
 * @param aiCloudModelDataSource 云端模型本地数据源
 * @param scope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class CloudModelStoreRepository @Inject constructor(
    private val aiCloudModelDataSource: AiCloudModelDataSource,
    @param:ApplicationScope scope: CoroutineScope,
) {

    /** 云端模型列表，内存缓存由数据库 Flow 同步。 */
    private val _models = MutableStateFlow<List<CloudModel>>(emptyList())

    /** 对外暴露的只读云端模型列表。 */
    val models: StateFlow<List<CloudModel>> = _models.asStateFlow()

    init {
        scope.launch {
            aiCloudModelDataSource.observeAll().collect { _models.value = it }
        }
    }

    /**
     * 读取当前选中的云端模型。
     *
     * @param selectedId 选中的模型标识
     * @return 云端模型，未匹配时为 null
     * @author Joker.X
     */
    fun activeModel(selectedId: String): CloudModel? =
        _models.value.firstOrNull { it.id == selectedId }

    /**
     * 新增一条云端模型。
     *
     * 从库读取当前列表再回写，避免内存缓存未及时刷新时丢写。
     *
     * @param model 云端模型
     * @author Joker.X
     */
    suspend fun add(model: CloudModel) {
        aiCloudModelDataSource.replaceAll(aiCloudModelDataSource.loadAll().filterNot { it.id == model.id } + model)
    }

    /**
     * 更新一条云端模型。
     *
     * @param model 云端模型
     * @author Joker.X
     */
    suspend fun update(model: CloudModel) {
        aiCloudModelDataSource.replaceAll(aiCloudModelDataSource.loadAll().map { if (it.id == model.id) model else it })
    }

    /**
     * 删除一条云端模型。
     *
     * @param id 模型标识
     * @author Joker.X
     */
    suspend fun remove(id: String) {
        aiCloudModelDataSource.replaceAll(aiCloudModelDataSource.loadAll().filterNot { it.id == id })
    }
}
