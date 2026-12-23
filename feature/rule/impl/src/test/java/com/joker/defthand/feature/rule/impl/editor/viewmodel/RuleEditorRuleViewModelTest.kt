package com.joker.defthand.feature.rule.impl.editor.viewmodel

import android.net.Uri
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.api.runtime.AiInferenceEngine
import com.joker.defthand.feature.ai.api.model.ModelCapabilities
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.rule.api.database.SubscriptionIndexDataSource
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.file.SubscriptionFileDataSource
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleField
import com.joker.defthand.feature.rule.api.model.RuleInheritNumberField
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.api.model.RuleTextField
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorSnapshotGateway
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleUiState
import com.joker.defthand.feature.rule.impl.editor.view.ADVANCED_RULE_FIELDS
import com.joker.defthand.feature.rule.impl.editor.view.resolveAdvancedExpanded
import com.joker.defthand.feature.rule.impl.editor.view.resolveFocusIndex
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
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout

/**
 * 规则编辑页表单 ViewModel 测试。
 *
 * 覆盖首次提交前不展示错误、提交后复验、保存锁、失败保留草稿、成功更新基准与确认流程。
 *
 * @author Joker.X
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RuleEditorRuleViewModelTest {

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
        val env = environment(ruleIndex = 0)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorRuleUiState.Ready }

        vm.onInheritNumberChange(com.joker.defthand.feature.rule.api.model.RuleInheritNumberField.MATCH_TIME, "十秒")
        assertTrue(vm.errors.value.isEmpty(), "首次提交前不展示错误")
        assertTrue(vm.isDirty.value)

        val firstError = vm.save()
        assertEquals(RuleField.MATCH_TIME, firstError, "保存时定位首个错误字段")
        assertTrue(vm.errors.value.containsKey(RuleField.MATCH_TIME))
        assertFalse(vm.saving.value, "校验失败不进入保存锁")

        vm.onInheritNumberChange(com.joker.defthand.feature.rule.api.model.RuleInheritNumberField.MATCH_TIME, "100")
        assertTrue(vm.errors.value.isEmpty(), "首次提交后输入变化应立即复验")
    }

    @Test
    fun advancedFieldErrorExpandsAndResolvesLatestFocusIndex() {
        val env = environment(ruleIndex = 0)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorRuleUiState.Ready }

        vm.onInheritNumberChange(RuleInheritNumberField.MATCH_TIME, "十秒")
        val firstError = vm.save()

        assertEquals(RuleField.MATCH_TIME, firstError, "顶栏保存返回首错高级字段")
        assertTrue(vm.errors.value.containsKey(RuleField.MATCH_TIME))
        val expanded = resolveAdvancedExpanded(false, vm.errors.value, ADVANCED_RULE_FIELDS)
        assertTrue(expanded, "高级字段错误触发高级区展开")
        val collapsedRows = ruleRows(expanded = false)
        assertNull(resolveFocusIndex(collapsedRows, firstError), "折叠高级区时字段不可见")
        val latestRows = ruleRows(expanded = expanded)
        val index = resolveFocusIndex(latestRows, firstError)
        assertNotNull(index, "展开后的最新表单条目应解析出可见下标")
        assertEquals(latestRows.indexOf(RuleField.MATCH_TIME), index)
    }

    @Test
    fun savingLocksDraftAndRejectsConcurrentSave() {
        val env = environment(ruleIndex = 0)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorRuleUiState.Ready }
        vm.onTextChange(RuleTextField.NAME, "修改名称")
        val gate = CountDownLatch(1)
        env.file.writeEntered = CountDownLatch(1)
        env.file.writeGate = gate

        assertNull(vm.save())
        assertTrue(env.file.writeEntered!!.await(3, TimeUnit.SECONDS), "保存应进入写入阶段")
        assertTrue(vm.saving.value, "保存期间处于锁状态")

        vm.onTextChange(RuleTextField.NAME, "保存期间输入")
        assertEquals("修改名称", vm.draft.value.name, "保存期间拒绝修改草稿")
        assertNull(vm.save(), "保存期间重复保存被拒绝")

        gate.countDown()
        waitUntil { !vm.saving.value && vm.exitCount == 1 }
    }

    @Test
    fun failureKeepsDraftAndUnlocksRetry() {
        val env = environment(ruleIndex = 0, failWrite = true)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorRuleUiState.Ready }
        vm.onTextChange(RuleTextField.NAME, "失败保留")

        assertNull(vm.save())
        waitUntil { !vm.saving.value }
        runBlocking { delay(50) }

        assertEquals("失败保留", vm.draft.value.name, "保存失败保留用户输入")
        assertTrue(vm.isDirty.value, "失败后仍标记未保存")
        assertEquals(0, vm.exitCount, "失败不离开页面")
        assertEquals(1, env.subscription().apps.first().groups.first().rules.size)
    }

    @Test
    fun successUpdatesBaselineWithSavedDraft() {
        val env = environment(ruleIndex = 0)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorRuleUiState.Ready }
        vm.onTextChange(RuleTextField.KEY, "")
        vm.onTextChange(RuleTextField.NAME, "新名称")

        assertNull(vm.save())
        waitUntil { vm.exitCount == 1 && !vm.saving.value }

        assertEquals("1", vm.draft.value.key, "保存后基准采用实际落盘草稿")
        assertEquals("新名称", vm.draft.value.name)
        assertFalse(vm.isDirty.value, "保存成功后清除未保存标记")
        val saved = env.subscription().apps.first().groups.first().rules.single()
        assertEquals("新名称", saved.name)
        assertEquals(1, saved.key)
    }

    @Test
    fun newRuleIsPersistedOnlyOnExplicitSave() {
        val env = environment(ruleIndex = null)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorRuleUiState.Ready }
        assertEquals("2", vm.draft.value.key, "新建规则预分配下一个可用键")
        assertEquals(1, env.subscription().apps.first().groups.first().rules.size, "未保存前不落盘")

        vm.onTextChange(RuleTextField.NAME, "新规则")
        assertEquals(1, env.subscription().apps.first().groups.first().rules.size, "编辑过程不自动保存")
        assertNull(vm.save())
        waitUntil { vm.exitCount == 1 && !vm.saving.value }

        assertFalse(vm.meta.value.isNew, "首次保存后转为既有规则")
        assertEquals(2, env.subscription().apps.first().groups.first().rules.size)
        assertEquals("新规则", vm.draft.value.name)
        assertFalse(vm.isDirty.value)
    }

    @Test
    fun backAndResetFollowConfirmationFlow() {
        val env = environment(ruleIndex = 0)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorRuleUiState.Ready }
        vm.onTextChange(RuleTextField.NAME, "草稿")

        vm.requestBack()
        assertEquals(FormConfirmation.Discard, vm.confirmation.value)
        assertEquals(0, vm.exitCount)
        vm.dismissConfirmation()
        assertEquals(FormConfirmation.None, vm.confirmation.value)
        assertEquals("草稿", vm.draft.value.name)

        vm.requestReset()
        assertEquals(FormConfirmation.Reset, vm.confirmation.value)
        vm.confirmReset()
        assertEquals("原名称", vm.draft.value.name, "重置恢复最近保存基准")
        assertFalse(vm.isDirty.value)

        vm.onTextChange(RuleTextField.NAME, "再次修改")
        vm.requestBack()
        vm.confirmDiscard()
        assertEquals(1, vm.exitCount, "确认放弃后退出页面")
    }

    @Test
    fun auxiliaryActionLocksEditingAndBackCancelsIt() {
        val env = environment(ruleIndex = 0)
        val captureGate = CompletableDeferred<Boolean>()
        val captureEntered = CountDownLatch(1)
        env.gateway.onCapture = {
            captureEntered.countDown()
            captureGate.await()
        }
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorRuleUiState.Ready }

        vm.onCaptureSnapshot()
        assertTrue(captureEntered.await(3, TimeUnit.SECONDS))
        assertEquals(RuleEditorActionKey.CaptureSnapshot, vm.activeAction.value)
        assertTrue(vm.actionRunning.value)
        vm.onTextChange(RuleTextField.NAME, "锁定")
        assertEquals("原名称", vm.draft.value.name, "辅助任务期间拒绝修改草稿")
        assertNull(vm.save(), "辅助任务期间拒绝保存")

        vm.requestBack()
        assertFalse(vm.actionRunning.value, "返回时取消辅助任务")
        assertNull(vm.activeAction.value)
        captureGate.complete(true)
    }

    private fun environment(ruleIndex: Int?, failWrite: Boolean = false): TestEnvironment {
        val file = FakeFileDataSource().apply { write(subscription()); this.failWrite = failWrite }
        val index = FakeIndexDataSource(RuleSubsItemEntity(id = 1L))
        val repository = SubscriptionRepository(index, file)
        return TestEnvironment(file, index, repository, ruleIndex)
    }

    private fun ruleRows(expanded: Boolean): AppFormItems<RuleField> = AppFormItems<RuleField>().apply {
        row("name", RuleField.NAME) {}
        row("advanced-toggle") {}
        RuleInheritNumberField.entries.forEach { field ->
            val ruleField = RuleField.of(field)
            row("advanced-${field.name}", ruleField, visible = expanded) {}
        }
    }

    private fun subscription(): RawSubscription = RawSubscription(
        id = 1L,
        name = "测试订阅",
        version = 1,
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
        private val ruleIndex: Int?,
    ) {
        val gateway = FakeSnapshotGateway()

        fun createViewModel(): TestViewModel = TestViewModel(
            navKey = RuleRoutes.RuleEditorRule(
                subscriptionId = 1L,
                scope = RuleRoutes.RuleGroupScope.App,
                appId = "com.example.app",
                groupKey = 1,
                ruleIndex = ruleIndex,
            ),
            subscriptionRepository = repository,
            snapshotGateway = gateway,
            aiEngineProvider = FakeAiEngineProvider,
            formState = RuleEditorRuleFormState(),
        )

        fun subscription(): RawSubscription = checkNotNull(file.read(1L))
    }

    private class TestViewModel(
        navKey: RuleRoutes.RuleEditorRule,
        subscriptionRepository: SubscriptionRepository,
        snapshotGateway: RuleEditorSnapshotGateway,
        aiEngineProvider: AiEngineProvider,
        formState: RuleEditorRuleFormState,
    ) : RuleEditorRuleViewModel(navKey, subscriptionRepository, snapshotGateway, aiEngineProvider, formState) {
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

    private class FakeSnapshotGateway : RuleEditorSnapshotGateway {
        var onCapture: suspend () -> Boolean = { true }

        override fun observeSnapshots(): Flow<List<RuleSnapshotRow>> = flowOf(emptyList())

        override suspend fun capture(): Boolean = onCapture()
    }

    private object FakeAiEngineProvider : AiEngineProvider {
        override fun current(): AiInferenceEngine = error("未使用")

        override fun capabilities(): ModelCapabilities = error("未使用")

        override fun isLocalActive(): Boolean = false

        override fun activeLocalModel(): LocalModel? = null
    }
}
