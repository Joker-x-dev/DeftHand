package com.joker.defthand.feature.rule.impl.editor.viewmodel

import kotlinx.coroutines.job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Job
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.ModelCapabilities
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.api.runtime.AiInferenceEngine
import com.joker.defthand.feature.rule.api.database.SubscriptionIndexDataSource
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.file.SubscriptionFileDataSource
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleRow
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorSnapshotGateway
import com.joker.defthand.feature.rule.impl.editor.view.ADVANCED_GROUP_FIELDS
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout

/**
 * 规则组编辑页表单 ViewModel 测试。
 *
 * 覆盖首次提交前不展示错误、提交后复验、保存锁、失败保留草稿、成功更新基准、
 * 确认流程、进入下级页前先保存以及规则增删随规则组保存。
 *
 * @author Joker.X
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RuleEditorGroupViewModelTest {

    /** 本用例创建的页面任务，测试调度器释放前需全部结束。 */
    private val pageJobs = mutableListOf<Job>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @AfterTest
    fun tearDown() {
        try {
            // 等待异步保存和事件收集退出，避免恢复主调度器时仍有并发访问。
            runBlocking { pageJobs.forEach { it.cancelAndJoin() } }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun firstSubmitShowsErrorsAndRevalidatesAfterEdit() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }

        vm.onTextChange(GroupTextField.MATCH_TIME, "十秒")
        assertTrue(vm.errors.value.isEmpty(), "首次提交前不展示错误")
        assertTrue(vm.isDirty.value)

        val firstError = vm.save()
        assertEquals(GroupField.MATCH_TIME, firstError, "保存时定位首个错误字段")
        assertTrue(vm.errors.value.containsKey(GroupField.MATCH_TIME))
        assertFalse(vm.saving.value, "校验失败不进入保存锁")

        vm.onTextChange(GroupTextField.MATCH_TIME, "100")
        assertTrue(vm.errors.value.isEmpty(), "首次提交后输入变化应立即复验")
    }

    @Test
    fun advancedFieldErrorExpandsAndResolvesFocusIndexAfterChildNavigationFailure() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }

        vm.onTextChange(GroupTextField.MATCH_TIME, "十秒")
        vm.onAddRule()

        assertEquals(GroupField.MATCH_TIME, vm.focusField.value, "进入下级页前校验失败应暴露首错字段")
        assertTrue(vm.navigations.isEmpty(), "校验失败不跳转下级页面")
        assertTrue(vm.errors.value.containsKey(GroupField.MATCH_TIME))
        val expanded = resolveAdvancedExpanded(false, vm.errors.value, ADVANCED_GROUP_FIELDS)
        assertTrue(expanded, "存在高级字段错误时高级区自动展开")
        val collapsedRows = groupRows(vm.meta.value.scope, expanded = false)
        assertNull(resolveFocusIndex(collapsedRows, vm.focusField.value), "折叠高级区时不可见字段无法定位")
        val latestRows = groupRows(vm.meta.value.scope, expanded = expanded)
        val index = resolveFocusIndex(latestRows, vm.focusField.value)
        assertNotNull(index, "展开后的最新表单条目应解析出可见下标")
        assertEquals(latestRows.indexOf(GroupField.MATCH_TIME), index)
        vm.onFocusFieldConsumed()
        assertNull(vm.focusField.value, "消费后清空待定位字段")
    }

    @Test
    fun topBarSaveReturnsAdvancedFieldAfterExpansion() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }

        vm.onTextChange(GroupTextField.MATCH_TIME, "十秒")
        val firstError = vm.save()

        assertEquals(GroupField.MATCH_TIME, firstError, "顶栏保存返回首错高级字段")
        val expanded = resolveAdvancedExpanded(false, vm.errors.value, ADVANCED_GROUP_FIELDS)
        assertTrue(expanded, "高级字段错误触发高级区展开")
        val rows = groupRows(vm.meta.value.scope, expanded = expanded)
        assertNotNull(resolveFocusIndex(rows, firstError), "最新表单条目应解析出可见下标")
    }

    @Test
    fun lazyItemsDoNotChangeFieldIndexes() {
        val rows = AppFormItems<GroupField>().apply {
            row("name", GroupField.NAME) {}
            row("desc", GroupField.DESC) {}
            row("advanced-match-time", GroupField.MATCH_TIME, visible = false) {}
            row("rules", GroupField.RULES) {}
            lazyItems {
                item(key = "rules-card") {}
                item(key = "rules-add") {}
            }
        }

        assertEquals(0, rows.indexOf(GroupField.NAME))
        assertEquals(1, rows.indexOf(GroupField.DESC))
        assertEquals(2, rows.indexOf(GroupField.RULES), "追加懒加载条目不影响字段行下标")
        assertNull(rows.indexOf(GroupField.MATCH_TIME), "隐藏字段不参与定位")
    }

    @Test
    fun interleavedLazyItemsAndAnchorsResolveIndexes() {
        val rows = AppFormItems<GroupField>().apply {
            row("name", GroupField.NAME) {}
            lazyItems {
                item(key = "list-empty") {}
                items(count = 3, key = { index -> "list-row-$index" }) {}
            }
            row("list", GroupField.ACTIVITY_IDS) {}
            lazyItems { item(key = "list-add") {} }
            anchor("apps", GroupField.APPS, visible = true)
            lazyItems { item(key = "apps-empty") {} }
            row("rules", GroupField.RULES) {}
            anchor("hidden", GroupField.MATCH_TIME, visible = false)
            lazyItems { item(key = "hidden-add") {} }
        }

        assertEquals(0, rows.indexOf(GroupField.NAME))
        assertEquals(5, rows.indexOf(GroupField.ACTIVITY_IDS), "前面的懒加载条目累计到字段下标")
        assertEquals(7, rows.indexOf(GroupField.APPS), "锚点指向其后的首个条目")
        assertEquals(8, rows.indexOf(GroupField.RULES))
        assertNull(rows.indexOf(GroupField.MATCH_TIME), "隐藏锚点不参与定位")
    }

    @Test
    fun trailingAnchorWithoutEntriesHasNoIndex() {
        val rows = AppFormItems<GroupField>().apply {
            row("name", GroupField.NAME) {}
            anchor("apps", GroupField.APPS, visible = true)
        }

        assertNull(rows.indexOf(GroupField.APPS), "末尾锚点没有可滚动目标")
    }

    @Test
    fun groupRulesFlowOnlyEmitsWhenRulesChange() = runBlocking {
        val firstRule = RuleDraft(
            scope = RuleRoutes.RuleGroupScope.App,
            key = "1",
            name = "原规则",
            matches = listOf("[text=\"a\"]"),
        )
        val secondRule = firstRule.copy(name = "新规则")
        val baseDraft = GroupDraft(
            scope = RuleRoutes.RuleGroupScope.App,
            appId = "com.example.app",
            name = "示例组",
            rules = listOf(firstRule),
        )

        val emissions = flowOf(
            baseDraft,
            baseDraft.copy(name = "改名不重算"),
            baseDraft.copy(desc = "描述不重算"),
            baseDraft.copy(rules = listOf(secondRule)),
        ).let { groupRulesFlow(it).toList() }

        assertEquals(2, emissions.size, "仅规则列表变化时重新生成规则条目")
        assertEquals("原规则", emissions.first().single().name)
        assertEquals("新规则", emissions.last().single().name)
        assertEquals(0, emissions.last().single().index)
    }

    @Test
    fun savingLocksDraftAndRejectsConcurrentSave() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }
        vm.onTextChange(GroupTextField.NAME, "修改名称")
        val gate = CountDownLatch(1)
        env.file.writeEntered = CountDownLatch(1)
        env.file.writeGate = gate

        assertNull(vm.save())
        assertTrue(env.file.writeEntered!!.await(3, TimeUnit.SECONDS), "保存应进入写入阶段")
        assertTrue(vm.saving.value, "保存期间处于锁状态")

        vm.onTextChange(GroupTextField.NAME, "保存期间输入")
        assertEquals("修改名称", vm.draft.value.name, "保存期间拒绝修改草稿")
        assertNull(vm.save(), "保存期间重复保存被拒绝")

        gate.countDown()
        waitUntil { !vm.saving.value && vm.exitCount == 1 }
    }

    @Test
    fun failureKeepsDraftAndUnlocksRetry() {
        val env = environment(groupKey = 1, failWrite = true)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }
        vm.onTextChange(GroupTextField.NAME, "失败保留")

        assertNull(vm.save())
        waitUntil { !vm.saving.value }
        runBlocking { delay(50) }

        assertEquals("失败保留", vm.draft.value.name, "保存失败保留用户输入")
        assertTrue(vm.isDirty.value, "失败后仍标记未保存")
        assertEquals(0, vm.exitCount, "失败不离开页面")
        assertEquals("示例组", env.subscription().apps.first().groups.first().name)
    }

    @Test
    fun successUpdatesBaselineWithSavedDraft() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }
        vm.onTextChange(GroupTextField.NAME, "新名称")

        assertNull(vm.save())
        waitUntil { vm.exitCount == 1 && !vm.saving.value }

        assertEquals("新名称", vm.draft.value.name)
        assertEquals(1, vm.meta.value.originalKey, "既有规则组保存后保持原键")
        assertFalse(vm.isDirty.value, "保存成功后清除未保存标记")
        assertEquals("新名称", env.subscription().apps.first().groups.first().name)
    }

    @Test
    fun newGroupIsPersistedOnlyOnExplicitSave() {
        val env = environment(groupKey = null)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }
        assertTrue(vm.meta.value.isNew)
        assertEquals("2", vm.draft.value.key, "新建规则组预分配下一个可用键")
        assertEquals(1, env.subscription().apps.first().groups.size, "未保存前不落盘")

        vm.onTextChange(GroupTextField.NAME, "新组")
        runBlocking { delay(200) }
        assertEquals(1, env.subscription().apps.first().groups.size, "编辑过程不自动保存")
        assertNull(vm.save())
        waitUntil { vm.exitCount == 1 && !vm.saving.value }

        assertFalse(vm.meta.value.isNew, "首次保存后转为既有规则组")
        assertEquals(2, vm.meta.value.originalKey)
        val groups = env.subscription().apps.first().groups
        assertEquals(2, groups.size)
        assertEquals(2, groups.last().key)
        assertEquals("新组", groups.last().name)
        assertFalse(vm.isDirty.value)
    }

    @Test
    fun backAndResetFollowConfirmationFlow() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }
        vm.onTextChange(GroupTextField.NAME, "草稿")

        vm.requestBack()
        assertEquals(FormConfirmation.Discard, vm.confirmation.value)
        assertEquals(0, vm.exitCount)
        vm.dismissConfirmation()
        assertEquals(FormConfirmation.None, vm.confirmation.value)
        assertEquals("草稿", vm.draft.value.name)

        vm.requestReset()
        assertEquals(FormConfirmation.Reset, vm.confirmation.value)
        vm.confirmReset()
        assertEquals("示例组", vm.draft.value.name, "重置恢复最近保存基准")
        assertFalse(vm.isDirty.value)

        vm.onTextChange(GroupTextField.NAME, "再次修改")
        vm.requestBack()
        vm.confirmDiscard()
        assertEquals(1, vm.exitCount, "确认放弃后退出页面")
    }

    @Test
    fun enteringChildPageSavesFirstAndFailureStays() {
        val env = environment(groupKey = 1, failWrite = true)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }
        vm.onTextChange(GroupTextField.NAME, "待保存")

        vm.onAddRule()
        waitUntil { !vm.saving.value }
        runBlocking { delay(50) }

        assertTrue(vm.navigations.isEmpty(), "保存失败不跳转下级页面")
        assertEquals(0, vm.exitCount, "保存失败停留在当前页")
        assertEquals("待保存", vm.draft.value.name, "失败保留草稿")
        assertEquals("示例组", env.subscription().apps.first().groups.first().name)
    }

    @Test
    fun enteringChildPageNavigatesWithSavedKey() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }
        vm.onTextChange(GroupTextField.NAME, "已保存")

        vm.onAddRule()
        waitUntil { vm.navigations.isNotEmpty() && !vm.saving.value }

        val navigation = vm.navigations.single()
        assertEquals(1, navigation.groupKey, "跳转携带实际保存的规则组键")
        assertNull(navigation.ruleIndex, "新增规则不指定规则下标")
        assertEquals(0, vm.exitCount, "进入下级页不退出当前页")
        assertEquals("已保存", env.subscription().apps.first().groups.first().name)
    }

    @Test
    fun newGroupNavigatesToChildWithSavedKey() {
        val env = environment(groupKey = null)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready }
        vm.onTextChange(GroupTextField.NAME, "新组")

        vm.onAddRule()
        waitUntil { vm.navigations.isNotEmpty() && !vm.saving.value }

        val navigation = vm.navigations.single()
        assertEquals(2, navigation.groupKey, "新建规则组先保存再携带实际键跳转")
        assertEquals(2, env.subscription().apps.first().groups.size)
    }

    @Test
    fun openingRuleNavigatesWithRowIndex() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready && vm.draft.value.rules.isNotEmpty() }

        vm.onOpenRule(ruleRow(0))
        waitUntil { vm.navigations.isNotEmpty() }

        val navigation = vm.navigations.single()
        assertEquals(1, navigation.groupKey)
        assertEquals(0, navigation.ruleIndex)
    }

    @Test
    fun ruleMutationsAreSavedWithGroup() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready && vm.draft.value.rules.isNotEmpty() }

        vm.onDuplicateRule(ruleRow(0), "副本")
        assertEquals(2, vm.draft.value.rules.size, "复制规则立即反映在草稿列表")
        assertEquals(1, env.subscription().apps.first().groups.first().rules.size, "规则增删不单独落盘")
        vm.onDeleteRule(ruleRow(0))
        assertEquals(1, vm.draft.value.rules.size)
        assertEquals("副本", vm.draft.value.rules.single().name)

        assertNull(vm.save())
        waitUntil { vm.exitCount == 1 && !vm.saving.value }

        val savedRules = env.subscription().apps.first().groups.first().rules
        assertEquals(1, savedRules.size, "规则增删随规则组一起保存")
        assertEquals(2, savedRules.single().key)
        assertEquals("副本", savedRules.single().name)
    }

    @Test
    fun returningFromRuleEditorReloadsRulesFromRepository() {
        val env = environment(groupKey = 1)
        val vm = env.createViewModel()
        waitUntil { vm.uiState.value == RuleEditorGroupUiState.Ready && vm.draft.value.rules.isNotEmpty() }

        // 模拟规则编辑页直接写入仓库：组页应刷新规则列表而不是保留旧草稿
        runBlocking {
            env.repository.mutateSubscription(1L) { subscription ->
                subscription.copy(
                    apps = subscription.apps.map { app ->
                        app.copy(
                            groups = app.groups.map { group ->
                                group.copy(
                                    rules = group.rules + RawSubscription.RawAppRule(
                                        key = 2,
                                        name = "规则页新增",
                                        matches = listOf("[text=\"b\"]"),
                                    ),
                                )
                            },
                        )
                    },
                )
            }
        }
        waitUntil { vm.draft.value.rules.size == 2 }

        assertEquals("规则页新增", vm.draft.value.rules.last().name)
        assertFalse(vm.isDirty.value, "正文回流不把页面标记为未保存")
    }

    private fun environment(groupKey: Int?, failWrite: Boolean = false): TestEnvironment {
        val file = FakeFileDataSource().apply { write(subscription()); this.failWrite = failWrite }
        val index = FakeIndexDataSource(RuleSubsItemEntity(id = 1L))
        val repository = SubscriptionRepository(index, file)
        return TestEnvironment(file, repository, groupKey)
    }

    private fun groupRows(
        scope: RuleRoutes.RuleGroupScope,
        expanded: Boolean,
    ): AppFormItems<GroupField> = AppFormItems<GroupField>().apply {
        row("name", GroupField.NAME) {}
        row("desc", GroupField.DESC) {}
        row("advanced-toggle") {}
        GroupField.entries
            .filter { field -> field.advanced && field.scope.matches(scope) }
            .forEach { field ->
                row("advanced-${field.name}", field, visible = expanded) {}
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
                                name = "原规则",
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

    private fun ruleRow(index: Int): RuleEditorRuleRow = RuleEditorRuleRow(
        index = index,
        ruleKey = 1,
        name = "原规则",
        action = "",
        selectorPreview = null,
        valid = true,
    )

    private inner class TestEnvironment(
        val file: FakeFileDataSource,
        val repository: SubscriptionRepository,
        private val groupKey: Int?,
    ) {
        fun createViewModel(): TestViewModel = TestViewModel(
            navKey = RuleRoutes.RuleEditorGroup(
                subscriptionId = 1L,
                scope = RuleRoutes.RuleGroupScope.App,
                appId = "com.example.app",
                groupKey = groupKey,
            ),
            subscriptionRepository = repository,
            snapshotGateway = FakeSnapshotGateway,
            aiEngineProvider = FakeAiEngineProvider,
            formState = RuleEditorGroupFormState(),
        ).also { pageJobs.add(it.viewModelScope.coroutineContext.job) }

        fun subscription(): RawSubscription = checkNotNull(file.read(1L))
    }

    private class TestViewModel(
        navKey: RuleRoutes.RuleEditorGroup,
        subscriptionRepository: SubscriptionRepository,
        snapshotGateway: RuleEditorSnapshotGateway,
        aiEngineProvider: AiEngineProvider,
        formState: RuleEditorGroupFormState,
    ) : RuleEditorGroupViewModel(navKey, subscriptionRepository, snapshotGateway, aiEngineProvider, formState) {
        var exitCount = 0
        val navigations = mutableListOf<NavigationCall>()

        override fun onExit() {
            exitCount++
        }

        override fun navigateToRuleEditorRule(
            subscriptionId: Long,
            scope: RuleRoutes.RuleGroupScope,
            appId: String?,
            groupKey: Int,
            ruleIndex: Int?,
        ) {
            navigations += NavigationCall(subscriptionId, scope, appId, groupKey, ruleIndex)
        }
    }

    private data class NavigationCall(
        val subscriptionId: Long,
        val scope: RuleRoutes.RuleGroupScope,
        val appId: String?,
        val groupKey: Int,
        val ruleIndex: Int?,
    )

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

    private object FakeSnapshotGateway : RuleEditorSnapshotGateway {
        override fun observeSnapshots(): Flow<List<RuleSnapshotRow>> = emptyFlow()

        override suspend fun capture(): Boolean = true

        override suspend fun latestSnapshot(): NodeSnapshot? = null
    }

    private object FakeAiEngineProvider : AiEngineProvider {
        override fun current(): AiInferenceEngine = error("未使用")

        override fun capabilities(): ModelCapabilities = error("未使用")

        override fun isLocalActive(): Boolean = false

        override fun activeLocalModel(): LocalModel? = null
    }
}
