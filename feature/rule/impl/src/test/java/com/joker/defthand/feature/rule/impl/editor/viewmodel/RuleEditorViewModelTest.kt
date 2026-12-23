package com.joker.defthand.feature.rule.impl.editor.viewmodel

import android.net.Uri
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.feature.rule.api.database.SubscriptionIndexDataSource
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.file.SubscriptionFileDataSource
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorField
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorUiState
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout

/**
 * 订阅编辑页表单 ViewModel 测试。
 *
 * 覆盖首次提交前不展示错误、提交后复验、保存锁、失败保留草稿、成功更新基准、确认流程、
 * 进入下级页前先保存以及跨标签页草稿保留。
 *
 * @author Joker.X
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RuleEditorViewModelTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun firstSubmitShowsErrorsAndRevalidatesAfterEdit() {
        val env = environment()
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value is RuleEditorUiState.Ready }

        vm.onVersionChange("十秒")
        assertTrue(vm.errors.value.isEmpty(), "首次提交前不展示错误")
        assertTrue(vm.isDirty.value)

        val firstError = vm.save()
        assertEquals(SubscriptionEditorField.VERSION, firstError, "保存时定位首个错误字段")
        assertTrue(vm.errors.value.containsKey(SubscriptionEditorField.VERSION))
        assertFalse(vm.saving.value, "校验失败不进入保存锁")

        vm.onVersionChange("2")
        assertTrue(vm.errors.value.isEmpty(), "首次提交后输入变化应立即复验")
    }

    @Test
    fun savingLocksDraftAndRejectsConcurrentSave() {
        val env = environment()
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value is RuleEditorUiState.Ready }
        vm.onNameChange("修改名称")
        val gate = CountDownLatch(1)
        env.file.writeEntered = CountDownLatch(1)
        env.file.writeGate = gate

        assertNull(vm.save())
        assertTrue(env.file.writeEntered!!.await(3, TimeUnit.SECONDS), "保存应进入写入阶段")
        assertTrue(vm.saving.value, "保存期间处于锁状态")

        vm.onNameChange("保存期间输入")
        assertEquals("修改名称", vm.draft.value.info.name, "保存期间拒绝修改草稿")
        assertNull(vm.save(), "保存期间重复保存被拒绝")

        gate.countDown()
        waitUntil { !vm.saving.value && !vm.isDirty.value }
        assertEquals("修改名称", env.subscription().name)
    }

    @Test
    fun failureKeepsDraftAndUnlocksRetry() {
        val env = environment(failWrite = true)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value is RuleEditorUiState.Ready }
        vm.onNameChange("失败保留")

        assertNull(vm.save())
        waitUntil { !vm.saving.value }
        runBlocking { delay(50) }

        assertEquals("失败保留", vm.draft.value.info.name, "保存失败保留用户输入")
        assertTrue(vm.isDirty.value, "失败后仍标记未保存")
        assertEquals("测试订阅", env.subscription().name)
    }

    @Test
    fun successUpdatesBaselineWithSavedDraft() {
        val env = environment()
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value is RuleEditorUiState.Ready }
        vm.onNameChange("新名称")
        vm.onAddCategory("广告", "5")
        vm.onUpsertApp(null, "com.example.new", "新应用")
        assertEquals("测试订阅", env.subscription().name, "编辑过程不自动保存")
        assertEquals(1, env.subscription().apps.size)

        assertNull(vm.save())
        waitUntil { !vm.saving.value && !vm.isDirty.value }

        val saved = env.subscription()
        assertEquals("新名称", saved.name)
        assertTrue(saved.categories.any { it.key == 5 && it.name == "广告" })
        assertTrue(saved.apps.any { it.id == "com.example.new" })
        assertEquals("新名称", vm.draft.value.info.name, "保存后基准采用实际落盘草稿")
        assertFalse(vm.isDirty.value, "保存成功后清除未保存标记")
    }

    @Test
    fun newSubscriptionIsPersistedOnlyOnExplicitSave() {
        val env = environment(subscriptionId = null)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value is RuleEditorUiState.Ready }
        assertTrue((vm.uiState.value as RuleEditorUiState.Ready).isNew)
        vm.onNameChange("新订阅")
        assertNull(env.file.read(-1L), "未保存前不落盘")

        assertNull(vm.save())
        waitUntil { !vm.saving.value && !vm.isDirty.value }

        val saved = env.file.read(-1L)
        assertNotNull(saved, "新建订阅保存后落库")
        assertEquals("新订阅", saved.name)
        assertTrue(runBlocking { env.index.queryItems() }.any { it.id == -1L }, "新订阅写入索引")
        assertFalse((vm.uiState.value as RuleEditorUiState.Ready).isNew, "首次保存后转为既有订阅")
        assertEquals(-1L, vm.draft.value.info.id)
    }

    @Test
    fun backAndResetFollowConfirmationFlow() {
        val env = environment()
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value is RuleEditorUiState.Ready }
        vm.onNameChange("草稿")

        vm.requestBack()
        assertEquals(FormConfirmation.Discard, vm.confirmation.value)
        assertEquals(0, vm.exitCount)
        vm.dismissConfirmation()
        assertEquals(FormConfirmation.None, vm.confirmation.value)
        assertEquals("草稿", vm.draft.value.info.name)

        vm.requestReset()
        assertEquals(FormConfirmation.Reset, vm.confirmation.value)
        vm.confirmReset()
        assertEquals("测试订阅", vm.draft.value.info.name, "重置恢复最近保存基准")
        assertFalse(vm.isDirty.value)

        vm.onNameChange("再次修改")
        vm.requestBack()
        vm.confirmDiscard()
        assertEquals(1, vm.exitCount, "确认放弃后退出页面")
    }

    @Test
    fun enteringChildPageSavesFirstAndStaysOnFailure() {
        val env = environment()
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value is RuleEditorUiState.Ready }
        vm.onVersionChange("十秒")
        val original = env.subscription()

        vm.onOpenApp("com.example.app")

        assertEquals(SubscriptionEditorField.VERSION, vm.focusField.value, "保存失败定位首个错误字段")
        assertTrue(vm.errors.value.containsKey(SubscriptionEditorField.VERSION))
        assertFalse(vm.saving.value)
        assertEquals("十秒", vm.draft.value.info.version, "保存失败保留草稿")
        assertEquals(original, env.subscription(), "校验失败不落库也不跳转")
    }

    @Test
    fun draftChangesAcrossTabsAreRetainedUntilExplicitSave() {
        val env = environment()
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value is RuleEditorUiState.Ready }
        val original = env.subscription()

        vm.onNameChange("跨标签")
        vm.onAddCategory("开屏", "7")
        vm.onUpsertApp(null, "com.example.other", "其他应用")

        assertEquals("跨标签", vm.draft.value.info.name)
        assertTrue(vm.draft.value.info.categories.any { it.key == "7" && it.name == "开屏" })
        assertTrue(vm.draft.value.apps.any { it.id == "com.example.other" })
        assertEquals(original, env.subscription(), "标签页草稿变更不立即落库")

        assertNull(vm.save())
        waitUntil { !vm.saving.value && !vm.isDirty.value }
        val saved = env.subscription()
        assertEquals("跨标签", saved.name)
        assertTrue(saved.categories.any { it.key == 7 && it.name == "开屏" })
        assertTrue(saved.apps.any { it.id == "com.example.other" })
    }

    @Test
    fun nameEditingDoesNotRebuildHeavyLists() {
        val env = environment()
        val vm = env.createViewModel()
        waitUntil {
            vm.uiState.value is RuleEditorUiState.Ready &&
                vm.apps.value.isNotEmpty() &&
                vm.globalGroups.value.isNotEmpty()
        }
        val apps = vm.apps.value
        val installedApps = vm.installedApps.value
        val globalGroups = vm.globalGroups.value

        vm.onNameChange("仅改名称")
        runBlocking { delay(100) }

        assertSame(apps, vm.apps.value, "修改订阅名称不重建应用列表")
        assertSame(installedApps, vm.installedApps.value, "修改订阅名称不重建已安装应用列表")
        assertSame(globalGroups, vm.globalGroups.value, "修改订阅名称不重建全局规则组列表")
    }

    private fun environment(subscriptionId: Long? = 1L, failWrite: Boolean = false): TestEnvironment {
        val file = FakeFileDataSource().apply { write(subscription()); this.failWrite = failWrite }
        val index = FakeIndexDataSource(RuleSubsItemEntity(id = 1L))
        val repository = SubscriptionRepository(index, file)
        return TestEnvironment(file, index, repository, subscriptionId)
    }

    private fun subscription(): RawSubscription = RawSubscription(
        id = 1L,
        name = "测试订阅",
        version = 1,
        categories = listOf(RawSubscription.RawCategory(key = 1, name = "默认")),
        globalGroups = listOf(
            RawSubscription.RawGlobalGroup(
                key = 0,
                name = "全局组",
                rules = listOf(
                    RawSubscription.RawGlobalRule(
                        key = 0,
                        name = "规则",
                        matches = listOf("[text=\"a\"]"),
                    ),
                ),
            ),
        ),
        apps = listOf(
            RawSubscription.RawApp(
                id = "com.example.app",
                name = "示例应用",
                groups = listOf(
                    RawSubscription.RawAppGroup(
                        key = 1,
                        name = "示例组",
                        rules = listOf(
                            RawSubscription.RawAppRule(
                                key = 1,
                                name = "原名称",
                                matches = listOf("[text=\"a\"]"),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    private fun waitUntil(condition: () -> Boolean) {
        runBlocking {
            withTimeout(5_000) {
                while (!condition()) {
                    delay(10)
                }
            }
        }
    }

    private inner class TestEnvironment(
        val file: FakeFileDataSource,
        val index: FakeIndexDataSource,
        val repository: SubscriptionRepository,
        private val subscriptionId: Long?,
    ) {
        fun createViewModel(): TestViewModel = TestViewModel(
            navKey = RuleRoutes.RuleEditor(subscriptionId = subscriptionId),
            subscriptionRepository = repository,
            formState = RuleEditorFormState(),
        )

        fun subscription(): RawSubscription = checkNotNull(file.read(1L))
    }

    private class TestViewModel(
        navKey: RuleRoutes.RuleEditor,
        subscriptionRepository: SubscriptionRepository,
        formState: RuleEditorFormState,
    ) : RuleEditorViewModel(navKey, subscriptionRepository, formState) {
        var exitCount = 0

        override fun onExit() {
            exitCount++
        }
    }

    private class FakeFileDataSource : SubscriptionFileDataSource {
        private val items = mutableMapOf<Long, RawSubscription>()
        var failWrite: Boolean = false
        var writeEntered: CountDownLatch? = null
        var writeGate: CountDownLatch? = null

        override fun read(id: Long): RawSubscription? = items[id]

        override fun write(subscription: RawSubscription) {
            writeEntered?.countDown()
            writeGate?.await(3, TimeUnit.SECONDS)
            if (failWrite) throw IOException("写入失败")
            items[subscription.id] = subscription
        }

        override fun delete(id: Long) {
            items.remove(id)
        }

        override fun exists(id: Long): Boolean = id in items

        override fun readText(uri: Uri): String = error("未使用")
    }

    private class FakeIndexDataSource(initial: RuleSubsItemEntity) : SubscriptionIndexDataSource {
        private val items = MutableStateFlow(listOf(initial))

        override fun observeItems(): Flow<List<RuleSubsItemEntity>> = items

        override suspend fun queryItems(): List<RuleSubsItemEntity> = items.value

        override suspend fun upsertItem(item: RuleSubsItemEntity) {
            items.value = items.value.filterNot { it.id == item.id } + item
        }

        override suspend fun updateItemEnable(id: Long, enable: Boolean) {
            items.value = items.value.map { if (it.id == id) it.copy(enable = enable) else it }
        }

        override suspend fun deleteItem(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
    }
}
