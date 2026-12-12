package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft

/**
 * 规则组增删改。
 *
 * 编辑模式的每个层级都只提交自己负责的节点，因此这里只提供「按作用域定位、按原键替换、按键删除」
 * 这几种原子变更，不做整份正文的重建。所有函数都是纯函数，便于在「读取最新正文 → 变换 → 写回」
 * 流程里直接使用，也便于单元测试覆盖。
 *
 * 应用规则组的键只在所属应用内唯一，全局规则组另属一套命名空间，因此所有入口都要求显式传入作用域。
 *
 * @author Joker.X
 */
object RuleDraftMutations {

    /**
     * 读取指定作用域的规则组草稿。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 规则组键
     * @return 规则组草稿，未找到时返回 null
     * @author Joker.X
     */
    fun groupDraft(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
    ): GroupDraft? = when (scope) {
        RuleGroupScope.Global -> subscription.globalGroups
            .find { it.key == groupKey }
            ?.let { RuleDraftConverter.toGroupDraft(it) }

        RuleGroupScope.App -> appId
            ?.let { id -> subscription.apps.find { it.id == id } }
            ?.groups
            ?.find { it.key == groupKey }
            ?.let { RuleDraftConverter.toGroupDraft(it, appId) }
    }

    /**
     * 收集同作用域下其它规则组的键。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param excludeKey 需要排除的规则组键，编辑既有规则组时传入自身键
     * @return 其它规则组的键集合
     * @author Joker.X
     */
    fun siblingGroupKeys(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        excludeKey: Int? = null,
    ): Set<Int> {
        val keys = when (scope) {
            RuleGroupScope.Global -> subscription.globalGroups.map { it.key }

            RuleGroupScope.App -> appId
                ?.let { id -> subscription.apps.find { it.id == id } }
                ?.groups
                ?.map { it.key }
                .orEmpty()
        }
        return keys.filter { it != excludeKey }.toSet()
    }

    /**
     * 收集同作用域下其它规则组的名称。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param excludeKey 需要排除的规则组键
     * @return 其它规则组的名称集合
     * @author Joker.X
     */
    fun siblingGroupNames(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        excludeKey: Int? = null,
    ): Set<String> {
        val names = when (scope) {
            RuleGroupScope.Global -> subscription.globalGroups.filter { it.key != excludeKey }.map { it.name }

            RuleGroupScope.App -> appId
                ?.let { id -> subscription.apps.find { it.id == id } }
                ?.groups
                ?.filter { it.key != excludeKey }
                ?.map { it.name }
                .orEmpty()
        }
        return names.toSet()
    }

    /**
     * 分配下一个规则组键。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @return 未被占用的规则组键
     * @author Joker.X
     */
    fun nextGroupKey(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
    ): Int {
        val keys = when (scope) {
            RuleGroupScope.Global -> subscription.globalGroups.map { it.key }

            RuleGroupScope.App -> appId
                ?.let { id -> subscription.apps.find { it.id == id } }
                ?.groups
                ?.map { it.key }
                .orEmpty()
        }
        return (keys.maxOrNull() ?: -1) + 1
    }

    /**
     * 新增或替换规则组。
     *
     * [originalKey] 为空表示新增，此时自动分配规则组键并追加到同作用域末尾；
     * 非空表示替换，按原键定位，草稿里的键允许被改写。
     *
     * **替换既有规则组时不写组内规则**：规则由规则编辑页维护，规则组表单里的规则列表只是展示用快照。
     * 若在此按草稿重写规则，用户在规则页的改动会在回到规则组页并保存时被旧快照覆盖。
     * 新增（含复制）时没有可保留的既有规则，因此按草稿写入，让复制出来的规则组带上组内规则。
     *
     * @param subscription 订阅正文
     * @param draft 规则组草稿
     * @param originalKey 编辑前的规则组键，新增时为 null
     * @return 变换后的订阅正文
     * @author Joker.X
     */
    fun upsertGroup(
        subscription: RawSubscription,
        draft: GroupDraft,
        originalKey: Int?,
        // 是否需要连带写入草稿里的规则列表：组页做规则复制/删除时，改动只在会话草稿里，
        // 而更新已存在的规则组默认保留正文旧规则（规则由规则页维护）——不打开这个开关，
        // 复制/删除会在落盘时被整段丢弃（见 BUGS.md #13）。
        includeRules: Boolean = false,
    ): RawSubscription {
        val key = draft.key?.trim()?.toIntOrNull()
            ?: originalKey
            ?: nextGroupKey(subscription, draft.scope, draft.appId)
        val resolved = draft.copy(key = key.toString())
        return when (draft.scope) {
            RuleGroupScope.Global -> {
                val existing = subscription.globalGroups.find { it.key == originalKey }
                val converted = RuleDraftConverter.toRawGlobalGroup(resolved)
                val raw = if (existing != null && !includeRules) {
                    converted.copy(rules = existing.rules)
                } else {
                    converted
                }
                subscription.copy(
                    globalGroups = if (existing != null) {
                        subscription.globalGroups.map { group ->
                            if (group.key == originalKey) raw else group
                        }
                    } else {
                        subscription.globalGroups + raw
                    },
                )
            }

            RuleGroupScope.App -> {
                val appId = draft.appId ?: return subscription
                subscription.copy(
                    apps = subscription.apps.map { app ->
                        if (app.id != appId) {
                            app
                        } else {
                            val existing = app.groups.find { it.key == originalKey }
                            val converted = RuleDraftConverter.toRawAppGroup(resolved)
                            val raw = if (existing != null && !includeRules) {
                    converted.copy(rules = existing.rules)
                } else {
                    converted
                }
                            app.copy(
                                groups = if (existing != null) {
                                    app.groups.map { group ->
                                        if (group.key == originalKey) raw else group
                                    }
                                } else {
                                    app.groups + raw
                                },
                            )
                        }
                    },
                )
            }
        }
    }

    /**
     * 删除规则组。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 规则组键
     * @return 变换后的订阅正文
     * @author Joker.X
     */
    fun removeGroup(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
    ): RawSubscription = when (scope) {
        RuleGroupScope.Global -> subscription.copy(
            globalGroups = subscription.globalGroups.filterNot { it.key == groupKey },
        )

        RuleGroupScope.App -> subscription.copy(
            apps = subscription.apps.map { app ->
                if (app.id != appId) {
                    app
                } else {
                    app.copy(groups = app.groups.filterNot { it.key == groupKey })
                }
            },
        )
    }

    /**
     * 读取指定规则草稿。
     *
     * 规则允许没有 `key`，因此定位使用组内下标；下标越界时返回 null，由页面展示空态。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 所属规则组键
     * @param ruleIndex 规则下标
     * @return 规则草稿，未找到时返回 null
     * @author Joker.X
     */
    fun ruleDraft(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
        ruleIndex: Int,
    ): RuleDraft? {
        val group = groupDraft(subscription, scope, appId, groupKey) ?: return null
        return group.rules.getOrNull(ruleIndex)
    }

    /**
     * 收集同组其它规则的键。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 所属规则组键
     * @param ruleIndex 需要排除的规则下标
     * @return 其它规则的键集合，未声明键的规则不参与
     * @author Joker.X
     */
    fun siblingRuleKeys(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
        ruleIndex: Int? = null,
    ): Set<Int> {
        val group = groupDraft(subscription, scope, appId, groupKey) ?: return emptySet()
        return group.rules
            .filterIndexed { index, _ -> index != ruleIndex }
            .mapNotNull { it.key?.trim()?.toIntOrNull() }
            .toSet()
    }

    /**
     * 分配下一个规则键。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 所属规则组键
     * @return 未被占用的规则键
     * @author Joker.X
     */
    fun nextRuleKey(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
    ): Int {
        val group = groupDraft(subscription, scope, appId, groupKey) ?: return 0
        return (group.rules.mapNotNull { it.key?.trim()?.toIntOrNull() }.maxOrNull() ?: -1) + 1
    }

    /**
     * 新增或替换规则。
     *
     * 同时按下标与编辑前的规则键定位：两者都吻合才替换，否则按新增追加。
     * 这样即使规则组页在此期间删除过规则导致下标偏移，也只会多出一条规则，不会改错其它规则。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 所属规则组键
     * @param draft 规则草稿
     * @param ruleIndex 编辑前的规则下标，新增时为 null
     * @param originalKey 编辑前的规则键，用于校验下标是否仍指向同一条规则
     * @return 变换后的订阅正文
     * @author Joker.X
     */
    fun upsertRule(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
        draft: RuleDraft,
        ruleIndex: Int?,
        originalKey: Int?,
    ): RawSubscription {
        // 规则允许没有 key：编辑既有规则时保持原样（可能仍是未声明），只有新建才分配，
        // 否则用户「打开规则再原样保存」会凭空多出一个 key。
        val typedKey = draft.key?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()
        val resolvedKey = when {
            typedKey != null -> typedKey
            ruleIndex != null -> originalKey
            else -> nextRuleKey(subscription, scope, appId, groupKey)
        }
        val resolved = draft.copy(key = resolvedKey?.toString())
        return when (scope) {
            RuleGroupScope.Global -> subscription.copy(
                globalGroups = subscription.globalGroups.map { group ->
                    if (group.key != groupKey) {
                        group
                    } else {
                        val raw = RuleDraftConverter.toRawGlobalRule(resolved)
                        group.copy(
                            rules = group.rules.replaceOrAppend(ruleIndex, originalKey, raw) { it.key },
                        )
                    }
                },
            )

            RuleGroupScope.App -> subscription.copy(
                apps = subscription.apps.map { app ->
                    if (app.id != appId) {
                        app
                    } else {
                        app.copy(
                            groups = app.groups.map { group ->
                                if (group.key != groupKey) {
                                    group
                                } else {
                                    val raw = RuleDraftConverter.toRawAppRule(resolved)
                                    group.copy(
                                        rules = group.rules.replaceOrAppend(ruleIndex, originalKey, raw) { it.key },
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }
    }

    /**
     * 按下标替换元素，下标与期望键不吻合时追加。
     *
     * 规则允许没有键，因此不能用键唯一定位；用「下标 + 编辑前键」双重校验，
     * 只在两者都吻合时才替换，避免下标偏移时改错其它规则。
     *
     * @param index 目标下标，为空表示追加
     * @param expectedKey 目标元素编辑前的键
     * @param value 新元素
     * @param keyOf 读取元素键的函数
     * @return 变换后的列表
     * @author Joker.X
     */
    private fun <T> List<T>.replaceOrAppend(
        index: Int?,
        expectedKey: Int?,
        value: T,
        keyOf: (T) -> Int?,
    ): List<T> {
        val target = index?.let { getOrNull(it) }
        return if (target != null && keyOf(target) == expectedKey) {
            mapIndexed { current, item -> if (current == index) value else item }
        } else {
            this + value
        }
    }

    /**
     * 删除规则。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 所属规则组键
     * @param ruleIndex 规则下标
     * @return 变换后的订阅正文
     * @author Joker.X
     */
    fun removeRule(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
        ruleIndex: Int,
    ): RawSubscription = when (scope) {
        RuleGroupScope.Global -> subscription.copy(
            globalGroups = subscription.globalGroups.map { group ->
                if (group.key != groupKey) {
                    group
                } else {
                    group.copy(rules = group.rules.filterIndexed { index, _ -> index != ruleIndex })
                }
            },
        )

        RuleGroupScope.App -> subscription.copy(
            apps = subscription.apps.map { app ->
                if (app.id != appId) {
                    app
                } else {
                    app.copy(
                        groups = app.groups.map { group ->
                            if (group.key != groupKey) {
                                group
                            } else {
                                group.copy(rules = group.rules.filterIndexed { index, _ -> index != ruleIndex })
                            }
                        },
                    )
                }
            },
        )
    }

    /**
     * 复制规则。
     *
     * 复制体拿到一个新的规则键并追加到组内末尾；键必须重新分配，否则重新加载时会被按键去重丢掉。
     * 规则名由调用方给出（页面负责本地化后缀），为空时沿用原名。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 所属规则组键
     * @param ruleIndex 被复制的规则下标
     * @param copiedName 复制体的规则名，为空时沿用原名
     * @return 变换后的订阅正文
     * @author Joker.X
     */
    fun duplicateRule(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
        ruleIndex: Int,
        copiedName: String? = null,
    ): RawSubscription {
        val draft = ruleDraft(subscription, scope, appId, groupKey, ruleIndex) ?: return subscription
        val newKey = nextRuleKey(subscription, scope, appId, groupKey)
        val copied = draft.copy(
            key = newKey.toString(),
            name = copiedName ?: draft.name,
            // 前置键引用的是同组其它规则，复制体不应自动继承，避免复制后行为与预期不符
            preKeys = emptyList(),
        )
        return upsertRule(
            subscription = subscription,
            scope = scope,
            appId = appId,
            groupKey = groupKey,
            draft = copied,
            ruleIndex = null,
            originalKey = null,
        )
    }

    /**
     * 复制规则组。
     *
     * 复制体拿到新的规则组键并追加到同作用域末尾；组内规则的键在规则组内唯一即可，
     * 因此可以原样保留，`preKeys` 等组内引用也一并保持有效。
     *
     * @param subscription 订阅正文
     * @param scope 作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 被复制的规则组键
     * @param copiedName 复制体的规则组名，由页面按当前语言生成
     * @return 变换后的订阅正文
     * @author Joker.X
     */
    fun duplicateGroup(
        subscription: RawSubscription,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
        copiedName: String?,
    ): RawSubscription {
        val draft = groupDraft(subscription, scope, appId, groupKey) ?: return subscription
        val copied = draft.copy(
            key = nextGroupKey(subscription, scope, appId).toString(),
            name = copiedName ?: draft.name,
        )
        return upsertGroup(subscription, copied, originalKey = null)
    }

    /**
     * 新增或修改应用。
     *
     * [originalAppId] 为空表示新增；非空表示按原包名定位并替换，此时应用下的规则组保持不变。
     * 应用包名是订阅内的身份标识，改动包名等于换一个应用，因此由页面决定是否允许，本方法只按参数执行。
     *
     * @param subscription 订阅正文
     * @param originalAppId 编辑前的应用包名，新增时为 null
     * @param appId 新的应用包名
     * @param name 应用名称，为空表示未填写
     * @return 变换后的订阅正文
     * @author Joker.X
     */
    fun upsertApp(
        subscription: RawSubscription,
        originalAppId: String?,
        appId: String,
        name: String?,
    ): RawSubscription {
        val existing = originalAppId?.let { id -> subscription.apps.find { it.id == id } }
        return if (existing != null) {
            subscription.copy(
                apps = subscription.apps.map { app ->
                    if (app.id != originalAppId) {
                        app
                    } else {
                        app.copy(id = appId, name = name?.takeIf { it.isNotBlank() })
                    }
                },
            )
        } else {
            subscription.copy(
                apps = subscription.apps + RawSubscription.RawApp(
                    id = appId,
                    name = name?.takeIf { it.isNotBlank() },
                ),
            )
        }
    }

    /**
     * 删除应用及其全部规则组。
     *
     * @param subscription 订阅正文
     * @param appId 应用包名
     * @return 变换后的订阅正文
     * @author Joker.X
     */
    fun removeApp(subscription: RawSubscription, appId: String): RawSubscription =
        subscription.copy(apps = subscription.apps.filterNot { it.id == appId })
}
