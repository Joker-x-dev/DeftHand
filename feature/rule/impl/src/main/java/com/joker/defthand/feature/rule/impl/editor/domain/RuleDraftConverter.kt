package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.api.model.SwipeDraft

/**
 * 规则编辑草稿与订阅正文的双向转换。
 *
 * 转换遵循三条约定，用于保证「打开编辑器再原样保存」不会改变订阅内容：
 *
 * 1. **可继承字段保留 null**：规则级的 `matchTime`、`fastQuery`、`activityIds` 等字段为空表示跟随规则组，
 *    与「显式取 0 或 false」语义不同，转换时不得折算成具体取值。
 * 2. **选择器列表归一化**：`matches`、`anyMatches` 等字段的 null 与空数组在 gkd 中等价，
 *    统一按「空数组即未声明」处理，写回时省略字段。
 * 3. **非本作用域字段原样保留**：应用规则不带全局专有字段，反之亦然；转换时按作用域丢弃，
 *    避免把不存在的字段写进订阅正文。
 *
 * 数值统一以文本承载，非数字文本在转换时按未声明处理；页面在保存前会先经过校验，
 * 因此非法数值不会走到这里。
 *
 * @author Joker.X
 */
object RuleDraftConverter {

    /**
     * 把订阅正文转换为订阅元信息与类别草稿。
     *
     * @param subscription 订阅正文
     * @return 订阅草稿
     * @author Joker.X
     */
    fun toSubscriptionDraft(subscription: RawSubscription): SubscriptionDraft = SubscriptionDraft(
        id = subscription.id,
        name = subscription.name,
        version = subscription.version.toString(),
        author = subscription.author,
        updateUrl = subscription.updateUrl,
        supportUri = subscription.supportUri,
        checkUpdateUrl = subscription.checkUpdateUrl,
        categories = subscription.categories.map { category ->
            CategoryDraft(
                key = category.key.toString(),
                name = category.name,
                enable = category.enable,
                desc = category.desc,
            )
        },
    )

    /**
     * 把订阅草稿写回订阅正文。
     *
     * 只替换元信息与规则类别，规则组正文由各自的编辑层级负责，避免主页草稿覆盖其它改动。
     *
     * @param subscription 原始订阅正文
     * @param draft 订阅草稿
     * @return 写回后的订阅正文
     * @author Joker.X
     */
    fun applySubscriptionDraft(
        subscription: RawSubscription,
        draft: SubscriptionDraft,
    ): RawSubscription = subscription.copy(
        name = draft.name.ifBlank { subscription.name },
        version = draft.version.toIntValue() ?: subscription.version,
        author = draft.author.blankToNull(),
        updateUrl = draft.updateUrl.blankToNull(),
        supportUri = draft.supportUri.blankToNull(),
        checkUpdateUrl = draft.checkUpdateUrl.blankToNull(),
        categories = draft.categories.map { category ->
            RawSubscription.RawCategory(
                key = category.key.toIntValue() ?: 0,
                name = category.name,
                enable = category.enable,
                desc = category.desc.blankToNull(),
            )
        },
    )

    /**
     * 新建订阅没有原始正文，只能从草稿生成；规则组留空，由后续编辑层级逐个加入。
     *
     * @param draft 订阅草稿
     * @param id 分配给新订阅的 ID
     * @return 订阅正文
     * @author Joker.X
     */
    fun newSubscriptionFrom(draft: SubscriptionDraft, id: Long): RawSubscription = RawSubscription(
        id = id,
        name = draft.name,
        version = draft.version.toIntValue() ?: 1,
        author = draft.author.blankToNull(),
        updateUrl = draft.updateUrl.blankToNull(),
        supportUri = draft.supportUri.blankToNull(),
        checkUpdateUrl = draft.checkUpdateUrl.blankToNull(),
        categories = draft.categories.map { category ->
            RawSubscription.RawCategory(
                key = category.key.toIntValue() ?: 0,
                name = category.name,
                enable = category.enable,
                desc = category.desc.blankToNull(),
            )
        },
    )

    /**
     * 把应用规则组转换为规则组草稿。
     *
     * @param group 应用规则组
     * @param appId 所属应用包名
     * @return 规则组草稿
     * @author Joker.X
     */
    fun toGroupDraft(group: RawSubscription.RawAppGroup, appId: String): GroupDraft = GroupDraft(
        scope = RuleGroupScope.App,
        appId = appId,
        key = group.key.toString(),
        name = group.name,
        desc = group.desc,
        enable = group.enable,
        order = group.order.toDraftText(),
        fastQuery = group.fastQuery,
        matchRoot = group.matchRoot,
        resetMatch = group.resetMatch,
        actionCd = group.actionCd.toDraftText(),
        actionCdKey = group.actionCdKey.toDraftText(),
        actionDelay = group.actionDelay.toDraftText(),
        actionMaximum = group.actionMaximum.toDraftText(),
        actionMaximumKey = group.actionMaximumKey.toDraftText(),
        forcedTime = group.forcedTime.toDraftText(),
        priorityTime = group.priorityTime.toDraftText(),
        priorityActionMaximum = group.priorityActionMaximum.toDraftText(),
        matchTime = group.matchTime.toDraftText(),
        matchDelay = group.matchDelay.toDraftText(),
        activityIds = group.activityIds,
        excludeActivityIds = group.excludeActivityIds,
        versionCode = group.versionCode.toDraft(),
        versionName = group.versionName.toDraft(),
        ignoreGlobalGroupMatch = group.ignoreGlobalGroupMatch,
        snapshotUrls = group.snapshotUrls,
        excludeSnapshotUrls = group.excludeSnapshotUrls,
        exampleUrls = group.exampleUrls,
        rules = group.rules.map { rule -> toRuleDraft(rule, RuleGroupScope.App) },
    )

    /**
     * 把全局规则组转换为规则组草稿。
     *
     * @param group 全局规则组
     * @return 规则组草稿
     * @author Joker.X
     */
    fun toGroupDraft(group: RawSubscription.RawGlobalGroup): GroupDraft = GroupDraft(
        scope = RuleGroupScope.Global,
        appId = null,
        key = group.key.toString(),
        name = group.name,
        desc = group.desc,
        enable = group.enable,
        order = group.order.toDraftText(),
        fastQuery = group.fastQuery,
        matchRoot = group.matchRoot,
        resetMatch = group.resetMatch,
        actionCd = group.actionCd.toDraftText(),
        actionCdKey = group.actionCdKey.toDraftText(),
        actionDelay = group.actionDelay.toDraftText(),
        actionMaximum = group.actionMaximum.toDraftText(),
        actionMaximumKey = group.actionMaximumKey.toDraftText(),
        forcedTime = group.forcedTime.toDraftText(),
        priorityTime = group.priorityTime.toDraftText(),
        priorityActionMaximum = group.priorityActionMaximum.toDraftText(),
        matchTime = group.matchTime.toDraftText(),
        matchDelay = group.matchDelay.toDraftText(),
        disableIfAppGroupMatch = group.disableIfAppGroupMatch,
        matchAnyApp = group.matchAnyApp,
        matchSystemApp = group.matchSystemApp,
        matchLauncher = group.matchLauncher,
        apps = group.apps?.map { app -> app.toDraft() },
        snapshotUrls = group.snapshotUrls,
        excludeSnapshotUrls = group.excludeSnapshotUrls,
        exampleUrls = group.exampleUrls,
        rules = group.rules.map { rule -> toRuleDraft(rule, RuleGroupScope.Global) },
    )

    /**
     * 把规则组草稿写回应用规则组。
     *
     * @param draft 规则组草稿
     * @return 应用规则组
     * @author Joker.X
     */
    fun toRawAppGroup(draft: GroupDraft): RawSubscription.RawAppGroup =
        RawSubscription.RawAppGroup(
            key = draft.key.toIntValue() ?: 0,
            name = draft.name,
            desc = draft.desc.blankToNull(),
            enable = draft.enable,
            order = draft.order.toIntValue(),
            fastQuery = draft.fastQuery,
            matchRoot = draft.matchRoot,
            resetMatch = draft.resetMatch.blankToNull(),
            actionCd = draft.actionCd.toLongValue(),
            actionCdKey = draft.actionCdKey.toIntValue(),
            actionDelay = draft.actionDelay.toLongValue(),
            actionMaximum = draft.actionMaximum.toIntValue(),
            actionMaximumKey = draft.actionMaximumKey.toIntValue(),
            forcedTime = draft.forcedTime.toLongValue(),
            priorityTime = draft.priorityTime.toLongValue(),
            priorityActionMaximum = draft.priorityActionMaximum.toIntValue(),
            matchTime = draft.matchTime.toLongValue(),
            matchDelay = draft.matchDelay.toLongValue(),
            activityIds = draft.activityIds,
            excludeActivityIds = draft.excludeActivityIds,
            versionCode = draft.versionCode?.toRaw(),
            versionName = draft.versionName?.toRaw(),
            ignoreGlobalGroupMatch = draft.ignoreGlobalGroupMatch,
            snapshotUrls = draft.snapshotUrls,
            excludeSnapshotUrls = draft.excludeSnapshotUrls,
            exampleUrls = draft.exampleUrls,
            rules = draft.rules.map { rule -> toRawAppRule(rule) },
        )

    /**
     * 把规则组草稿写回全局规则组。
     *
     * @param draft 规则组草稿
     * @return 全局规则组
     * @author Joker.X
     */
    fun toRawGlobalGroup(draft: GroupDraft): RawSubscription.RawGlobalGroup =
        RawSubscription.RawGlobalGroup(
            key = draft.key.toIntValue() ?: 0,
            name = draft.name,
            desc = draft.desc.blankToNull(),
            enable = draft.enable,
            order = draft.order.toIntValue(),
            fastQuery = draft.fastQuery,
            matchRoot = draft.matchRoot,
            resetMatch = draft.resetMatch.blankToNull(),
            actionCd = draft.actionCd.toLongValue(),
            actionCdKey = draft.actionCdKey.toIntValue(),
            actionDelay = draft.actionDelay.toLongValue(),
            actionMaximum = draft.actionMaximum.toIntValue(),
            actionMaximumKey = draft.actionMaximumKey.toIntValue(),
            forcedTime = draft.forcedTime.toLongValue(),
            priorityTime = draft.priorityTime.toLongValue(),
            priorityActionMaximum = draft.priorityActionMaximum.toIntValue(),
            matchTime = draft.matchTime.toLongValue(),
            matchDelay = draft.matchDelay.toLongValue(),
            disableIfAppGroupMatch = draft.disableIfAppGroupMatch.blankToNull(),
            matchAnyApp = draft.matchAnyApp,
            matchSystemApp = draft.matchSystemApp,
            matchLauncher = draft.matchLauncher,
            apps = draft.apps?.map { app -> app.toRaw() },
            snapshotUrls = draft.snapshotUrls,
            excludeSnapshotUrls = draft.excludeSnapshotUrls,
            exampleUrls = draft.exampleUrls,
            rules = draft.rules.map { rule -> toRawGlobalRule(rule) },
        )

    /**
     * 把应用规则转换为规则草稿。
     *
     * @param rule 应用规则
     * @param scope 作用域，由调用方按所属规则组传入
     * @return 规则草稿
     * @author Joker.X
     */
    fun toRuleDraft(rule: RawSubscription.RawAppRule, scope: RuleGroupScope): RuleDraft = RuleDraft(
        scope = scope,
        key = rule.key.toDraftText(),
        name = rule.name,
        action = rule.action,
        preKeys = rule.preKeys.orEmpty().map { key -> key.toString() },
        matches = rule.matches.orEmpty(),
        anyMatches = rule.anyMatches.orEmpty(),
        excludeMatches = rule.excludeMatches.orEmpty(),
        excludeAllMatches = rule.excludeAllMatches.orEmpty(),
        position = rule.position.toDraft(),
        swipeArg = rule.swipeArg.toDraft(),
        snapshotUrls = rule.snapshotUrls,
        excludeSnapshotUrls = rule.excludeSnapshotUrls,
        exampleUrls = rule.exampleUrls,
        resetMatch = rule.resetMatch,
        matchTime = rule.matchTime.toDraftText(),
        matchDelay = rule.matchDelay.toDraftText(),
        actionCd = rule.actionCd.toDraftText(),
        actionDelay = rule.actionDelay.toDraftText(),
        actionMaximum = rule.actionMaximum.toDraftText(),
        actionMaximumKey = rule.actionMaximumKey.toDraftText(),
        actionCdKey = rule.actionCdKey.toDraftText(),
        forcedTime = rule.forcedTime.toDraftText(),
        priorityTime = rule.priorityTime.toDraftText(),
        priorityActionMaximum = rule.priorityActionMaximum.toDraftText(),
        fastQuery = rule.fastQuery,
        matchRoot = rule.matchRoot,
        order = rule.order.toDraftText(),
        activityIds = rule.activityIds,
        excludeActivityIds = rule.excludeActivityIds,
        versionCode = rule.versionCode.toDraft(),
        versionName = rule.versionName.toDraft(),
    )

    /**
     * 把全局规则转换为规则草稿。
     *
     * @param rule 全局规则
     * @param scope 作用域，由调用方按所属规则组传入
     * @return 规则草稿
     * @author Joker.X
     */
    fun toRuleDraft(rule: RawSubscription.RawGlobalRule, scope: RuleGroupScope): RuleDraft = RuleDraft(
        scope = scope,
        key = rule.key.toDraftText(),
        name = rule.name,
        action = rule.action,
        preKeys = rule.preKeys.orEmpty().map { key -> key.toString() },
        matches = rule.matches.orEmpty(),
        anyMatches = rule.anyMatches.orEmpty(),
        excludeMatches = rule.excludeMatches.orEmpty(),
        excludeAllMatches = rule.excludeAllMatches.orEmpty(),
        position = rule.position.toDraft(),
        swipeArg = rule.swipeArg.toDraft(),
        snapshotUrls = rule.snapshotUrls,
        excludeSnapshotUrls = rule.excludeSnapshotUrls,
        exampleUrls = rule.exampleUrls,
        resetMatch = rule.resetMatch,
        matchTime = rule.matchTime.toDraftText(),
        matchDelay = rule.matchDelay.toDraftText(),
        actionCd = rule.actionCd.toDraftText(),
        actionDelay = rule.actionDelay.toDraftText(),
        actionMaximum = rule.actionMaximum.toDraftText(),
        actionMaximumKey = rule.actionMaximumKey.toDraftText(),
        actionCdKey = rule.actionCdKey.toDraftText(),
        forcedTime = rule.forcedTime.toDraftText(),
        priorityTime = rule.priorityTime.toDraftText(),
        priorityActionMaximum = rule.priorityActionMaximum.toDraftText(),
        fastQuery = rule.fastQuery,
        matchRoot = rule.matchRoot,
        order = rule.order.toDraftText(),
        matchAnyApp = rule.matchAnyApp,
        matchSystemApp = rule.matchSystemApp,
        matchLauncher = rule.matchLauncher,
        // 规则级应用例外没有 enable 语义，但模型按原值保留，避免无损回写时丢字段
        apps = rule.apps?.map { app -> app.toDraft() },
    )

    /**
     * 把规则草稿写回应用规则。
     *
     * @param draft 规则草稿
     * @return 应用规则
     * @author Joker.X
     */
    fun toRawAppRule(draft: RuleDraft): RawSubscription.RawAppRule =
        RawSubscription.RawAppRule(
            key = draft.key.toIntValue(),
            name = draft.name.blankToNull(),
            action = draft.action.blankToNull(),
            preKeys = draft.preKeys.toIntListOrNull(),
            matches = draft.matches.ifEmpty { null },
            anyMatches = draft.anyMatches.ifEmpty { null },
            excludeMatches = draft.excludeMatches.ifEmpty { null },
            excludeAllMatches = draft.excludeAllMatches.ifEmpty { null },
            position = draft.position?.toRaw(),
            swipeArg = draft.swipeArg?.toRaw(),
            snapshotUrls = draft.snapshotUrls,
            excludeSnapshotUrls = draft.excludeSnapshotUrls,
            exampleUrls = draft.exampleUrls,
            resetMatch = draft.resetMatch.blankToNull(),
            matchTime = draft.matchTime.toLongValue(),
            matchDelay = draft.matchDelay.toLongValue(),
            actionCd = draft.actionCd.toLongValue(),
            actionDelay = draft.actionDelay.toLongValue(),
            actionMaximum = draft.actionMaximum.toIntValue(),
            actionMaximumKey = draft.actionMaximumKey.toIntValue(),
            actionCdKey = draft.actionCdKey.toIntValue(),
            forcedTime = draft.forcedTime.toLongValue(),
            priorityTime = draft.priorityTime.toLongValue(),
            priorityActionMaximum = draft.priorityActionMaximum.toIntValue(),
            fastQuery = draft.fastQuery,
            matchRoot = draft.matchRoot,
            order = draft.order.toIntValue(),
            activityIds = draft.activityIds,
            excludeActivityIds = draft.excludeActivityIds,
            versionCode = draft.versionCode?.toRaw(),
            versionName = draft.versionName?.toRaw(),
        )

    /**
     * 把规则草稿写回全局规则。
     *
     * @param draft 规则草稿
     * @return 全局规则
     * @author Joker.X
     */
    fun toRawGlobalRule(draft: RuleDraft): RawSubscription.RawGlobalRule =
        RawSubscription.RawGlobalRule(
            key = draft.key.toIntValue(),
            name = draft.name.blankToNull(),
            action = draft.action.blankToNull(),
            preKeys = draft.preKeys.toIntListOrNull(),
            matches = draft.matches.ifEmpty { null },
            anyMatches = draft.anyMatches.ifEmpty { null },
            excludeMatches = draft.excludeMatches.ifEmpty { null },
            excludeAllMatches = draft.excludeAllMatches.ifEmpty { null },
            position = draft.position?.toRaw(),
            swipeArg = draft.swipeArg?.toRaw(),
            snapshotUrls = draft.snapshotUrls,
            excludeSnapshotUrls = draft.excludeSnapshotUrls,
            exampleUrls = draft.exampleUrls,
            resetMatch = draft.resetMatch.blankToNull(),
            matchTime = draft.matchTime.toLongValue(),
            matchDelay = draft.matchDelay.toLongValue(),
            actionCd = draft.actionCd.toLongValue(),
            actionDelay = draft.actionDelay.toLongValue(),
            actionMaximum = draft.actionMaximum.toIntValue(),
            actionMaximumKey = draft.actionMaximumKey.toIntValue(),
            actionCdKey = draft.actionCdKey.toIntValue(),
            forcedTime = draft.forcedTime.toLongValue(),
            priorityTime = draft.priorityTime.toLongValue(),
            priorityActionMaximum = draft.priorityActionMaximum.toIntValue(),
            fastQuery = draft.fastQuery,
            matchRoot = draft.matchRoot,
            order = draft.order.toIntValue(),
            matchAnyApp = draft.matchAnyApp,
            matchSystemApp = draft.matchSystemApp,
            matchLauncher = draft.matchLauncher,
            apps = draft.apps?.map { app -> app.toRaw() },
        )

    /**
     * 把文本转换为整数。
     *
     * @return 整数值，空文本或非数字文本返回 null
     * @author Joker.X
     */
    private fun String?.toIntValue(): Int? = this?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()

    /**
     * 把文本转换为长整数。
     *
     * @return 长整数值，空文本或非数字文本返回 null
     * @author Joker.X
     */
    private fun String?.toLongValue(): Long? = this?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull()

    /**
     * 把整数转换为草稿文本。
     *
     * @return 文本，原值为 null 时返回 null
     * @author Joker.X
     */
    private fun Int?.toDraftText(): String? = this?.toString()

    /**
     * 把长整数转换为草稿文本。
     *
     * @return 文本，原值为 null 时返回 null
     * @author Joker.X
     */
    private fun Long?.toDraftText(): String? = this?.toString()

    /**
     * 把字符串列表转换为整数列表。
     *
     * @return 整数列表，全部元素非法或列表为空时返回 null
     * @author Joker.X
     */
    private fun List<String>.toIntListOrNull(): List<Int>? =
        mapNotNull { it.trim().toIntOrNull() }.ifEmpty { null }

    /**
     * 把空白文本收敛为 null。
     *
     * @return 去空白后的文本，空文本返回 null
     * @author Joker.X
     */
    private fun String?.blankToNull(): String? = this?.takeIf { it.isNotBlank() }

    /**
     * 把位置转换为草稿。
     *
     * @return 位置草稿，原值为 null 或全为空时返回 null
     * @author Joker.X
     */
    private fun RawSubscription.Position?.toDraft(): PositionDraft? {
        val position = this ?: return null
        return PositionDraft(
            left = position.left,
            top = position.top,
            right = position.right,
            bottom = position.bottom,
            x = position.x,
            y = position.y,
        ).takeUnless { it.isEmpty }
    }

    /**
     * 把草稿写回位置。
     *
     * @return 位置，字段全为空时返回 null
     * @author Joker.X
     */
    private fun PositionDraft.toRaw(): RawSubscription.Position? {
        if (isEmpty) return null
        return RawSubscription.Position(
            left = left.blankToNull(),
            top = top.blankToNull(),
            right = right.blankToNull(),
            bottom = bottom.blankToNull(),
            x = x.blankToNull(),
            y = y.blankToNull(),
        )
    }

    /**
     * 把滑动参数转换为草稿。
     *
     * @return 滑动参数草稿，原值为 null 时返回 null
     * @author Joker.X
     */
    private fun RawSubscription.SwipeArg?.toDraft(): SwipeDraft? {
        val swipeArg = this ?: return null
        return SwipeDraft(
            start = swipeArg.start.toDraft() ?: PositionDraft(),
            end = swipeArg.end.toDraft() ?: PositionDraft(),
            duration = swipeArg.duration.toDraftText(),
        )
    }

    /**
     * 把草稿写回滑动参数。
     *
     * @return 滑动参数，起点为空时返回 null
     * @author Joker.X
     */
    private fun SwipeDraft.toRaw(): RawSubscription.SwipeArg? {
        val rawStart = start.toRaw() ?: return null
        return RawSubscription.SwipeArg(
            start = rawStart,
            end = end.toRaw(),
            duration = duration.toLongValue() ?: 0L,
        )
    }

    /**
     * 把整数匹配器转换为草稿。
     *
     * @return 匹配器草稿，原值为 null 时返回 null
     * @author Joker.X
     */
    private fun RawSubscription.IntegerMatcher?.toDraft(): IntMatcherDraft? {
        val matcher = this ?: return null
        return IntMatcherDraft(
            minimum = matcher.minimum.toDraftText(),
            maximum = matcher.maximum.toDraftText(),
            include = matcher.include.orEmpty().map { it.toString() },
            exclude = matcher.exclude.orEmpty().map { it.toString() },
        )
    }

    /**
     * 把草稿写回整数匹配器。
     *
     * @return 整数匹配器
     * @author Joker.X
     */
    private fun IntMatcherDraft.toRaw(): RawSubscription.IntegerMatcher =
        RawSubscription.IntegerMatcher(
            minimum = minimum.toIntValue(),
            maximum = maximum.toIntValue(),
            include = include.mapNotNull { it.trim().toIntOrNull() }.ifEmpty { null },
            exclude = exclude.mapNotNull { it.trim().toIntOrNull() }.ifEmpty { null },
        )

    /**
     * 把字符串匹配器转换为草稿。
     *
     * @return 匹配器草稿，原值为 null 时返回 null
     * @author Joker.X
     */
    private fun RawSubscription.StringMatcher?.toDraft(): StringMatcherDraft? {
        val matcher = this ?: return null
        return StringMatcherDraft(
            pattern = matcher.pattern,
            include = matcher.include.orEmpty(),
            exclude = matcher.exclude.orEmpty(),
        )
    }

    /**
     * 把草稿写回字符串匹配器。
     *
     * @return 字符串匹配器
     * @author Joker.X
     */
    private fun StringMatcherDraft.toRaw(): RawSubscription.StringMatcher =
        RawSubscription.StringMatcher(
            pattern = pattern.blankToNull(),
            include = include.ifEmpty { null },
            exclude = exclude.ifEmpty { null },
        )

    /**
     * 把全局应用配置转换为草稿。
     *
     * @return 应用配置草稿
     * @author Joker.X
     */
    private fun RawSubscription.RawGlobalApp.toDraft(): GlobalAppDraft = GlobalAppDraft(
        id = id,
        enable = enable,
        activityIds = activityIds,
        excludeActivityIds = excludeActivityIds,
        versionCode = versionCode.toDraft(),
        versionName = versionName.toDraft(),
    )

    /**
     * 把应用配置草稿写回全局应用配置。
     *
     * @return 全局应用配置
     * @author Joker.X
     */
    private fun GlobalAppDraft.toRaw(): RawSubscription.RawGlobalApp =
        RawSubscription.RawGlobalApp(
            id = id,
            enable = enable,
            activityIds = activityIds,
            excludeActivityIds = excludeActivityIds,
            versionCode = versionCode?.toRaw(),
            versionName = versionName?.toRaw(),
        )
}
