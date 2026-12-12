package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftConverter
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes

/**
 * 规则编辑草稿转换测试。
 *
 * 编辑模式的核心风险是「打开编辑器再原样保存，订阅内容却变了」，因此这里以真实订阅为准做穷举往返：
 * 每一个全局规则组、应用规则组与组内规则都必须原样还原，同时单独验证「跟随规则组」的未声明状态不被固化。
 *
 * @author Joker.X
 */
class RuleDraftConverterTest {

    @Test
    fun realSubscriptionGroupDraftRoundTrips() {
        val subscription = realSubscription()
        var groupCount = 0

        subscription.globalGroups.forEachIndexed { index, group ->
            val draft = RuleDraftConverter.toGroupDraft(group)
            assertEquals(
                group,
                RuleDraftConverter.toRawGlobalGroup(draft),
                "全局规则组 #$index「${group.name}」往返不一致",
            )
            groupCount++
        }

        subscription.apps.forEach { app ->
            app.groups.forEachIndexed { index, group ->
                val draft = RuleDraftConverter.toGroupDraft(group, app.id)
                assertEquals(
                    group,
                    RuleDraftConverter.toRawAppGroup(draft),
                    "应用规则组 ${app.id} #$index「${group.name}」往返不一致",
                )
                groupCount++
            }
        }

        assertTrue(groupCount > 100, "真实订阅应覆盖足够多的规则组，实际 $groupCount")
    }

    @Test
    fun realSubscriptionMetaDraftRoundTrips() {
        val subscription = realSubscription()

        val draft = RuleDraftConverter.toSubscriptionDraft(subscription)

        assertEquals(subscription.id, draft.id)
        assertEquals(subscription.name, draft.name)
        assertEquals(subscription.version.toString(), draft.version)
        assertEquals(subscription.categories.size, draft.categories.size)
        assertEquals(subscription, RuleDraftConverter.applySubscriptionDraft(subscription, draft))
    }

    @Test
    fun inheritableRuleFieldsKeepUndeclaredState() {
        val group = decodeAppGroup(
            """
            {
              id: -6,
              name: '继承语义',
              version: 1,
              apps: [{
                id: 'com.example.app',
                groups: [{
                  key: 0,
                  name: '组',
                  matchTime: 10000,
                  fastQuery: true,
                  activityIds: 'com.example.app.MainActivity',
                  versionCode: { minimum: 1 },
                  rules: [{ key: 0, matches: '[text="a"]' }]
                }]
              }]
            }
            """.trimIndent(),
        )

        val ruleDraft = RuleDraftConverter.toRuleDraft(group.rules.single(), RuleGroupScope.App)

        // 规则级未声明的字段必须保持 null，保存时才不会把「跟随规则组」固化成具体取值。
        assertNull(ruleDraft.matchTime, "规则级 matchTime 未声明时应保持 null")
        assertNull(ruleDraft.fastQuery, "规则级 fastQuery 未声明时应保持 null")
        assertNull(ruleDraft.activityIds, "规则级 activityIds 未声明时应保持 null")
        assertNull(ruleDraft.versionCode, "规则级 versionCode 未声明时应保持 null")
        assertNull(ruleDraft.resetMatch, "规则级 resetMatch 未声明时应保持 null")
        assertNull(ruleDraft.action, "规则级 action 未声明时应保持 null")

        val groupDraft = RuleDraftConverter.toGroupDraft(group, "com.example.app")
        assertEquals("10000", groupDraft.matchTime, "规则组级取值应被保留")
        assertEquals(true, groupDraft.fastQuery)
        assertEquals(listOf("com.example.app.MainActivity"), groupDraft.activityIds)

        // 未声明字段不得在写回时被补成显式取值。
        assertNull(RuleDraftConverter.toRawAppRule(ruleDraft).matchTime)
        assertNull(RuleDraftConverter.toRawAppRule(ruleDraft).fastQuery)
        assertNull(RuleDraftConverter.toRawAppRule(ruleDraft).activityIds)
    }

    @Test
    fun ruleOverrideValuesAreWrittenExplicitly() {
        val group = decodeAppGroup(
            """
            {
              id: -7,
              name: '覆盖语义',
              version: 1,
              apps: [{
                id: 'com.example.app',
                groups: [{
                  key: 0,
                  name: '组',
                  matchTime: 10000,
                  rules: [{
                    key: 3,
                    name: '覆盖规则',
                    action: 'back',
                    matchTime: 2000,
                    fastQuery: false,
                    order: -5,
                    activityIds: ['com.example.app.OtherActivity'],
                    matches: ['[text="a"]', '[text="b"]']
                  }]
                }]
              }]
            }
            """.trimIndent(),
        )

        val original = group.rules.single()
        val draft = RuleDraftConverter.toRuleDraft(original, RuleGroupScope.App)

        assertEquals("2000", draft.matchTime, "显式取值应以文本保留")
        assertEquals(false, draft.fastQuery, "显式 false 必须与未声明区分")
        assertEquals(listOf("com.example.app.OtherActivity"), draft.activityIds)
        assertEquals(listOf("[text=\"a\"]", "[text=\"b\"]"), draft.matches)
        assertEquals(original, RuleDraftConverter.toRawAppRule(draft))
    }

    @Test
    fun scopeSpecificFieldsDoNotLeakBetweenScopes() {
        val appGroup = decodeAppGroup(
            """
            {
              id: -8, name: '作用域', version: 1,
              apps: [{ id: 'com.example.app', groups: [{
                key: 0, name: '组',
                activityIds: 'com.example.app.MainActivity',
                versionCode: { minimum: 2 },
                ignoreGlobalGroupMatch: true,
                rules: [{ key: 0, matches: '[text="a"]' }]
              }] }]
            }
            """.trimIndent(),
        )
        val globalGroup = decodeGlobalGroup(
            """
            {
              id: -9, name: '作用域', version: 1,
              globalGroups: [{
                key: 0, name: '全局组',
                disableIfAppGroupMatch: '开屏广告',
                matchAnyApp: true,
                apps: [{ id: 'com.example.app', enable: false }],
                rules: [{ key: 0, matches: '[text="a"]' }]
              }]
            }
            """.trimIndent(),
        )

        val appDraft = RuleDraftConverter.toGroupDraft(appGroup, "com.example.app")
        assertNull(appDraft.disableIfAppGroupMatch, "应用规则组草稿不应带全局专有字段")
        assertNull(appDraft.matchAnyApp)
        assertNull(appDraft.apps)
        assertTrue(appDraft.activityIds != null, "应用规则组草稿应保留作用范围字段")

        val globalDraft = RuleDraftConverter.toGroupDraft(globalGroup)
        assertNull(globalDraft.activityIds, "全局规则组草稿不应带应用专有字段")
        assertNull(globalDraft.versionCode)
        assertNull(globalDraft.ignoreGlobalGroupMatch)
        assertEquals("开屏广告", globalDraft.disableIfAppGroupMatch)
    }

    @Test
    fun positionAndSwipeArgumentRoundTrip() {
        val group = decodeAppGroup(
            """
            {
              id: -10, name: '位置', version: 1,
              apps: [{ id: 'com.example.app', groups: [{
                key: 0, name: '组',
                rules: [
                  {
                    key: 0,
                    action: 'clickCenter',
                    position: { left: 'width * 0.5', top: 'height * 0.9' },
                    matches: '[text="a"]'
                  },
                  {
                    key: 1,
                    action: 'swipe',
                    swipeArg: {
                      start: { x: 'width * 0.5', y: 'height * 0.8' },
                      end: { x: 'width * 0.5', y: 'height * 0.2' },
                      duration: 300
                    },
                    matches: '[text="b"]'
                  }
                ]
              }] }]
            }
            """.trimIndent(),
        )

        group.rules.forEach { rule ->
            val draft = RuleDraftConverter.toRuleDraft(rule, RuleGroupScope.App)
            assertEquals(rule, RuleDraftConverter.toRawAppRule(draft), "位置与滑动参数应无损往返")
        }

        val clickDraft = RuleDraftConverter.toRuleDraft(group.rules[0], RuleGroupScope.App)
        assertNotNull(clickDraft.position, "坐标动作应解析出位置草稿")
        assertEquals("width * 0.5", clickDraft.position?.left)
        assertEquals("height * 0.9", clickDraft.position?.top)

        val swipeDraft = RuleDraftConverter.toRuleDraft(group.rules[1], RuleGroupScope.App)
        assertNotNull(swipeDraft.swipeArg, "滑动动作应解析出滑动草稿")
        assertEquals("300", swipeDraft.swipeArg?.duration)
        assertEquals("height * 0.8", swipeDraft.swipeArg?.start?.y)
    }

    @Test
    fun versionMatchersRoundTripIncludingLegacyFields() {
        val group = decodeAppGroup(
            """
            {
              id: -11, name: '版本匹配', version: 1,
              apps: [{ id: 'com.example.app', groups: [{
                key: 0, name: '组',
                versionNames: ['1.0.0'],
                excludeVersionNames: ['2.0.0'],
                rules: [{ key: 0, matches: '[text="a"]', versionCodes: [10, 20] }]
              }] }]
            }
            """.trimIndent(),
        )

        val groupDraft = RuleDraftConverter.toGroupDraft(group, "com.example.app")
        assertEquals(listOf("1.0.0"), groupDraft.versionName?.include)
        assertEquals(listOf("2.0.0"), groupDraft.versionName?.exclude)
        assertEquals(listOf("10", "20"), groupDraft.rules.single().versionCode?.include)

        assertEquals(group, RuleDraftConverter.toRawAppGroup(groupDraft), "旧版版本字段应无损往返")
    }

    @Test
    fun newGroupDraftDefaultsToValidShape() {
        val draft = GroupDraft(scope = RuleGroupScope.App, appId = "com.example.app", name = "新建组")

        // 新建草稿只填写组名时，其余字段都应保持未声明，不产生多余字段。
        assertNull(draft.key)
        assertNull(draft.enable)
        assertEquals(emptyList(), draft.rules)

        val raw = RuleDraftConverter.toRawAppGroup(draft)
        assertEquals(0, raw.key)
        assertEquals("新建组", raw.name)
        assertNull(raw.enable)
        assertNull(raw.fastQuery)
        assertEquals(emptyList(), raw.rules)
    }

    @Test
    fun newRuleDraftDefaultsToClickedNodeAction() {
        val draft = RuleDraft(scope = RuleGroupScope.App, key = "0", matches = listOf("[text=\"跳过\"]"))

        val raw = RuleDraftConverter.toRawAppRule(draft)

        assertEquals(0, raw.key)
        assertEquals(listOf("[text=\"跳过\"]"), raw.matches)
        assertNull(raw.action, "未声明动作时不应写入 action 字段")
        assertEquals(RuleDraft.DEFAULT_ACTION, "clickNode", "页面按 clickNode 展示未声明动作")
    }

    /**
     * 读取真实订阅。
     *
     * @return 订阅数据
     * @author Joker.X
     */
    private fun realSubscription(): RawSubscription {
        val stream = checkNotNull(RuleDraftConverterTest::class.java.getResourceAsStream("/mrlc-v152.json5")) {
            "缺少测试资源 mrlc-v152.json5"
        }
        return SubscriptionJson5.decode(stream.bufferedReader().use { it.readText() })
    }

    /**
     * 解析只包含单个应用规则组的订阅。
     *
     * @param source 订阅文本
     * @return 应用规则组
     * @author Joker.X
     */
    private fun decodeAppGroup(source: String): RawSubscription.RawAppGroup =
        SubscriptionJson5.decode(source).apps.single().groups.single()

    /**
     * 解析只包含单个全局规则组的订阅。
     *
     * @param source 订阅文本
     * @return 全局规则组
     * @author Joker.X
     */
    private fun decodeGlobalGroup(source: String): RawSubscription.RawGlobalGroup =
        SubscriptionJson5.decode(source).globalGroups.single()
}
