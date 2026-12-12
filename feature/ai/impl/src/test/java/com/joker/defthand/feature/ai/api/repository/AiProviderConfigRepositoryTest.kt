package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiProviderConfigStoreDataSource
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfigEntries
import com.joker.defthand.feature.ai.api.model.agent.LocalModelDownloadState
import com.joker.defthand.feature.ai.api.model.agent.LocalModelPreference
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepositoryImpl

/**
 * 模型供应商配置仓库测试。
 *
 * 覆盖空集合默认值、多条配置的新增 / 更新 / 删除 / 切换选中、失败时保留原值、旧格式容错与恢复
 * 默认；仓库是供应商页与 Agent 运行入口的唯一配置来源，任何行为偏差都会让设置与实际请求不一致。
 *
 * @author Joker.X
 */
class AiProviderConfigRepositoryTest {

    /** 未保存过配置时列表为空，运行期回落到内置服务商目录首项。 */
    @Test
    fun `首次使用没有配置并回落到内置服务商默认值`() {
        val repository = repository(FakeStoreDataSource())
        assertTrue(repository.configs.value.isEmpty())
        assertEquals("", repository.selectedConfigId.value)
        assertNull(repository.selectedConfig.value)
        val config = repository.config.value
        val provider = BuiltinProviders.PROVIDERS.first()
        assertEquals(provider.id, config.providerId)
        assertEquals(provider.baseUrl, config.baseUrl)
        assertEquals(provider.providerType, config.providerType)
        assertTrue(config.autoCompactionEnabled)
        assertEquals(LocalModelPreference(), config.localModel)
    }

    /** 新增配置分配标识、自动选中并落库。 */
    @Test
    fun `新增配置分配标识并选中`() = runBlocking {
        val store = FakeStoreDataSource()
        val repository = repository(store)
        val result = repository.addConfig(config(model = "first"))
        val added = result.getOrThrow()
        assertTrue(added.configId.isNotEmpty())
        assertEquals(listOf(added), repository.configs.value)
        assertEquals(added.configId, repository.selectedConfigId.value)
        assertEquals(added, repository.selectedConfig.value)
        assertEquals(added, store.saved?.configs?.single())
        assertEquals(added.configId, store.saved?.selectedConfigId)
    }

    /** 多条配置按新增顺序排列，仅选中项进入运行期配置。 */
    @Test
    fun `多条配置按新增顺序排列`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        val first = repository.addConfig(config(model = "first")).getOrThrow()
        val second = repository.addConfig(config(model = "second")).getOrThrow()
        assertEquals(listOf("first", "second"), repository.configs.value.map { it.model })
        assertEquals(second.configId, repository.selectedConfigId.value)
        assertEquals("second", repository.config.value.model)
        // 切换选中项只改变选中标识，配置内容不变。
        assertTrue(repository.selectConfig(first.configId).isSuccess)
        assertEquals(first.configId, repository.selectedConfigId.value)
        assertEquals("first", repository.config.value.model)
        assertEquals(listOf("first", "second"), repository.configs.value.map { it.model })
    }

    /** 更新按标识原位替换，并保持选中项与列表顺序。 */
    @Test
    fun `更新配置原位替换并保留选中项`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        val first = repository.addConfig(config(model = "first")).getOrThrow()
        val second = repository.addConfig(config(model = "second")).getOrThrow()
        val updated = first.copy(model = "first-updated", apiKey = "new-key")
        assertTrue(repository.updateConfig(updated).isSuccess)
        assertEquals(listOf("first-updated", "second"), repository.configs.value.map { it.model })
        assertEquals("new-key", repository.configs.value.first().apiKey)
        assertEquals(second.configId, repository.selectedConfigId.value)
    }

    /** 删除选中项时选中最接近的一条，避免运行期配置落空。 */
    @Test
    fun `删除选中配置后选中最接近的一条`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        val first = repository.addConfig(config(model = "first")).getOrThrow()
        val second = repository.addConfig(config(model = "second")).getOrThrow()
        val third = repository.addConfig(config(model = "third")).getOrThrow()
        assertTrue(repository.selectConfig(second.configId).isSuccess)
        assertTrue(repository.deleteConfig(second.configId).isSuccess)
        assertEquals(listOf(first.configId, third.configId), repository.configs.value.map { it.configId })
        assertEquals(third.configId, repository.selectedConfigId.value)
        assertEquals("third", repository.config.value.model)
    }

    /** 删除最后一条配置后清空选中项，运行期回落到内置默认值。 */
    @Test
    fun `删除最后一条配置后清空选中项`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        val only = repository.addConfig(config(model = "only")).getOrThrow()
        assertTrue(repository.deleteConfig(only.configId).isSuccess)
        assertTrue(repository.configs.value.isEmpty())
        assertEquals("", repository.selectedConfigId.value)
        assertEquals(BuiltinProviders.PROVIDERS.first().id, repository.config.value.providerId)
    }

    /** 切换不存在的配置返回失败且不改变状态。 */
    @Test
    fun `切换不存在的配置返回失败`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        val only = repository.addConfig(config(model = "only")).getOrThrow()
        val result = repository.selectConfig("missing")
        assertTrue(result.isFailure)
        assertEquals(only.configId, repository.selectedConfigId.value)
    }

    /** 选中项停用时运行期配置回落到首个启用项。 */
    @Test
    fun `选中项停用时回落到首个启用配置`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        val disabled = repository.addConfig(config(model = "disabled").copy(enabled = false)).getOrThrow()
        repository.addConfig(config(model = "enabled")).getOrThrow()
        // 模拟历史状态下选中项指向停用配置。
        assertTrue(repository.selectConfig(disabled.configId).isSuccess)
        assertEquals(disabled.configId, repository.selectedConfigId.value)
        assertEquals("enabled", repository.config.value.model)
    }

    /** 全部配置停用时运行期配置回落到内置服务商默认值。 */
    @Test
    fun `全部配置停用时回落到内置默认值`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        repository.addConfig(config(model = "only").copy(enabled = false)).getOrThrow()
        assertTrue(repository.configs.value.single().enabled.not())
        assertEquals(BuiltinProviders.PROVIDERS.first().id, repository.config.value.providerId)
    }

    /** 新增停用配置不接管当前选中项。 */
    @Test
    fun `新增停用配置不接管选中项`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        val first = repository.addConfig(config(model = "first")).getOrThrow()
        repository.addConfig(config(model = "second").copy(enabled = false)).getOrThrow()
        assertEquals(first.configId, repository.selectedConfigId.value)
        assertEquals("first", repository.config.value.model)
    }

    /** 保存失败时保留原列表，不接受未持久化的内存状态。 */
    @Test
    fun `保存失败时保留原列表`() = runBlocking {
        val store = FakeStoreDataSource(writeFailure = IllegalStateException("写入失败"))
        val repository = repository(store)
        val result = repository.addConfig(config(model = "demo"))
        assertTrue(result.isFailure)
        assertTrue(repository.configs.value.isEmpty())
        assertNull(store.saved)
    }

    /** 读取异常时保留空列表并返回失败，界面可提示重试。 */
    @Test
    fun `读取异常时保留空列表`() = runBlocking {
        val store = FakeStoreDataSource(readFailure = IllegalStateException("读取失败"))
        val repository = repository(store)
        val result = repository.reload()
        assertTrue(result.isFailure)
        assertTrue(repository.configs.value.isEmpty())
    }

    /** 读取已保存集合时恢复列表与选中项。 */
    @Test
    fun `读取已保存集合恢复选中项`() {
        val saved = AiProviderConfigEntries(
            configs = listOf(
                config(configId = "cfg-1", model = "first"),
                config(configId = "cfg-2", model = "second"),
            ),
            selectedConfigId = "cfg-2",
        )
        val repository = repository(FakeStoreDataSource(stored = saved))
        assertEquals(listOf("cfg-1", "cfg-2"), repository.configs.value.map { it.configId })
        assertEquals("cfg-2", repository.selectedConfigId.value)
        assertEquals("second", repository.config.value.model)
    }

    /** 悬空选中项的已保存集合在读取时收敛到首项。 */
    @Test
    fun `悬空选中项收敛到首项`() {
        val saved = AiProviderConfigEntries(
            configs = listOf(config(configId = "cfg-1", model = "first")),
            selectedConfigId = "missing",
        )
        val repository = repository(FakeStoreDataSource(stored = saved))
        assertEquals("cfg-1", repository.selectedConfigId.value)
    }

    /** 恢复默认清除持久化内容并回到空列表。 */
    @Test
    fun `恢复默认清除持久化内容`() = runBlocking {
        val store = FakeStoreDataSource()
        val repository = repository(store)
        repository.addConfig(config(model = "demo")).getOrThrow()
        val result = repository.restoreDefault()
        assertTrue(result.isSuccess)
        assertTrue(store.cleared)
        assertTrue(repository.configs.value.isEmpty())
        assertEquals(BuiltinProviders.PROVIDERS.first().id, repository.config.value.providerId)
    }

    /** 端侧偏好随配置保存，配置列表不丢失该字段。 */
    @Test
    fun `端侧偏好随配置保存`() = runBlocking {
        val repository = repository(FakeStoreDataSource())
        val localModel = LocalModelPreference(downloadState = LocalModelDownloadState.INSTALLED)
        val added = repository.addConfig(config(model = "demo").copy(localModel = localModel)).getOrThrow()
        assertEquals(localModel, repository.configs.value.single().localModel)
        assertEquals(localModel, added.localModel)
    }

    /** 构造使用无界调度的仓库，构造期完成首次读取。 */
    private fun repository(store: AiProviderConfigStoreDataSource): AiProviderConfigRepositoryImpl =
        AiProviderConfigRepositoryImpl(store, CoroutineScope(Dispatchers.Unconfined + SupervisorJob()))

    /**
     * 构造测试用配置。
     *
     * @param configId 配置标识，空字符串表示由仓库分配
     * @param model 模型标识
     * @return 供应商配置
     * @author Joker.X
     */
    private fun config(configId: String = "", model: String = ""): AiProviderConfig = AiProviderConfig(
        configId = configId,
        providerId = "builtin-deepseek",
        providerName = "DeepSeek",
        baseUrl = "https://api.deepseek.com",
        apiKey = "secret-key",
        model = model,
    )

    /**
     * 内存假数据源。
     *
     * @param stored 初始已保存集合
     * @param readFailure 读取时抛出的异常
     * @param writeFailure 写入时返回的失败
     * @author Joker.X
     */
    private class FakeStoreDataSource(
        var stored: AiProviderConfigEntries? = null,
        private val readFailure: Throwable? = null,
        private val writeFailure: Throwable? = null,
    ) : AiProviderConfigStoreDataSource {

        /** 最近一次成功写入的集合。 */
        var saved: AiProviderConfigEntries? = null
            private set

        /** 是否执行过清除。 */
        var cleared: Boolean = false
            private set

        override suspend fun readEntries(): AiProviderConfigEntries? {
            readFailure?.let { throw it }
            return stored
        }

        override suspend fun writeEntries(entries: AiProviderConfigEntries): Result<Unit> {
            writeFailure?.let { return Result.failure(it) }
            saved = entries
            stored = entries
            return Result.success(Unit)
        }

        override suspend fun clearEntries(): Result<Unit> {
            cleared = true
            stored = null
            return Result.success(Unit)
        }
    }
}
