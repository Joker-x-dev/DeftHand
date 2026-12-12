package com.joker.defthand.feature.rule.api.model

import android.graphics.Rect
import com.joker.defthand.feature.rule.api.model.RuleGroupType
import com.joker.defthand.feature.rule.api.selector.Selector
import com.joker.defthand.feature.rule.api.selector.SelectorCompileResult
import com.joker.defthand.feature.rule.api.selector.SelectorTypeResult
import com.joker.defthand.feature.rule.api.selector.ruleSelectorTypeModel
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import li.songe.json5.Json5
import net.objecthunter.exp4j.Expression
import net.objecthunter.exp4j.ExpressionBuilder

/**
 * 订阅原始数据模型，字段与 gkd 订阅文件保持一致。
 *
 * 订阅文件采用 JSON5 语法，顶层包含订阅元信息、规则类别、全局规则组和应用规则组。
 * 规则组通过名称为「类别名」前缀的方式自动归属类别，不额外维护类别与规则组的关联关系。
 *
 * @param id 订阅 ID，负数表示本地订阅
 * @param name 订阅名称
 * @param version 订阅版本号
 * @param author 订阅作者
 * @param updateUrl 订阅文件来源地址
 * @param supportUri 订阅反馈地址
 * @param checkUpdateUrl 版本检查地址，可为相对路径
 * @param globalGroups 全局规则组
 * @param categories 规则类别
 * @param apps 应用规则组
 * @author Joker.X
 */
@Serializable
data class RawSubscription(
    val id: Long,
    val name: String,
    val version: Int,
    val author: String? = null,
    val updateUrl: String? = null,
    val supportUri: String? = null,
    val checkUpdateUrl: String? = null,
    val globalGroups: List<RawGlobalGroup> = emptyList(),
    val categories: List<RawCategory> = emptyList(),
    val apps: List<RawApp> = emptyList(),
) {

    /** 订阅是否不包含任何规则内容。 */
    val isEmpty: Boolean
        get() = globalGroups.isEmpty() && apps.all { it.groups.isEmpty() } && categories.isEmpty()

    /** 订阅是否包含可执行规则。 */
    val hasRule: Boolean
        get() = globalGroups.isNotEmpty() || apps.any { it.groups.isNotEmpty() }

    /** 全部应用规则组。 */
    val appGroups: List<RawAppGroup>
        get() = apps.flatMap { it.groups }

    /** 规则组总数，包含全局规则组与应用规则组。 */
    val groupsSize: Int
        get() = appGroups.size + globalGroups.size

    /** 规则总数。 */
    val rulesSize: Int
        get() = appGroups.sumOf { it.rules.size } + globalGroups.sumOf { it.rules.size }

    /**
     * 按类别键获取类别，缺失时返回占位类别。
     *
     * @param key 类别键
     * @return 类别定义，缺失时返回禁用占位类别
     * @author Joker.X
     */
    fun getSafeCategory(key: Int): RawCategory =
        categories.find { it.key == key } ?: RawCategory(key = key, name = key.toString(), enable = false)

    /** 类别键到该类别下应用列表的映射，同一条规则组只归属首个匹配类别。 */
    private val categoryAppsMap: Map<Int, List<RawApp>> by lazy {
        val map = mutableMapOf<Int, MutableList<RawApp>>()
        val usedGroups = mutableListOf<RawAppGroup>()
        categories.forEach { category ->
            apps.forEach { app ->
                val subGroups = app.groups.filter { group ->
                    group.name.startsWith(category.name) && usedGroups.none { it === group }
                }
                if (subGroups.isNotEmpty()) {
                    usedGroups.addAll(subGroups)
                    map.getOrPut(category.key, ::mutableListOf).add(app.copy(groups = subGroups))
                }
            }
        }
        map
    }

    /** 类别键到该类别下规则组列表的映射。 */
    private val categoryGroupsMap: Map<Int, List<RawAppGroup>> by lazy {
        categoryAppsMap.mapValues { (_, categoryApps) -> categoryApps.flatMap { it.groups } }
    }

    /**
     * 按应用包名获取规则组。
     *
     * @param appId 应用包名
     * @return 该应用的规则组列表，应用不存在时返回空列表
     * @author Joker.X
     */
    fun getAppGroups(appId: String): List<RawAppGroup> =
        apps.find { it.id == appId }?.groups ?: emptyList()

    /**
     * 按应用包名获取应用。
     *
     * @param appId 应用包名
     * @return 应用定义，订阅中不存在时返回空规则组的占位应用
     * @author Joker.X
     */
    fun getApp(appId: String): RawApp =
        apps.find { it.id == appId } ?: RawApp(id = appId, groups = emptyList())

    /**
     * 按规则组反查所属应用。
     *
     * @param group 规则组
     * @return 所属应用
     * @throws IllegalStateException 当规则组不属于任何应用时抛出
     * @author Joker.X
     */
    fun getAppByGroup(group: RawAppGroup): RawApp =
        apps.find { app -> app.groups.any { it === group } }
            ?: error("规则组 ${group.name} 未归属任何应用")

    /**
     * 获取类别的兼容说明。
     *
     * @param categoryKey 类别键
     * @return 类别自带的说明，缺失时按规模生成说明，无内容时返回 null
     * @author Joker.X
     */
    fun getCategoryCompatDesc(categoryKey: Int): String? {
        val category = getSafeCategory(categoryKey)
        if (!category.desc.isNullOrBlank()) return category.desc
        val groupSize = categoryGroupsMap[categoryKey]?.size ?: 0
        if (groupSize <= 0) return null
        val appSize = categoryAppsMap[categoryKey]?.size ?: 0
        return "${appSize}应用/${groupSize}规则"
    }

    /** 全局规则组键到「已存在同名分类应用规则组」的应用集合映射。 */
    val globalGroupAppGroupNameDisableMap: Map<Int, Set<String>> by lazy {
        globalGroups.mapNotNull { group ->
            val name = group.disableIfAppGroupMatch ?: return@mapNotNull null
            val prefix = name.ifEmpty { group.name }
            group.key to apps.filter { app ->
                app.groups.any { appGroup ->
                    appGroup.ignoreGlobalGroupMatch != true && appGroup.name.startsWith(prefix)
                }
            }.map { it.id }.toHashSet()
        }.toMap()
    }

    /**
     * 判断全局规则组在指定应用内是否被内置禁用。
     *
     * @param globalGroup 全局规则组
     * @param appId 应用包名
     * @return 内置禁用时为 true
     * @author Joker.X
     */
    fun getGlobalGroupInnerDisabled(globalGroup: RawGlobalGroup, appId: String): Boolean {
        if (globalGroup.appIdEnable[appId] == false) return true
        return globalGroupAppGroupNameDisableMap[globalGroup.key]?.contains(appId) == true
    }

    /**
     * 按类别键获取该类别下的应用。
     *
     * 应用是否属于类别取决于其规则组名称是否以类别名称开头，且同一条规则组只归属首个匹配类别。
     *
     * @param categoryKey 类别键
     * @return 该类别下的应用列表
     * @author Joker.X
     */
    fun getCategoryApps(categoryKey: Int): List<RawApp> {
        val category = categories.find { it.key == categoryKey } ?: return emptyList()
        val usedGroups = mutableListOf<RawAppGroup>()
        return apps.mapNotNull { app ->
            val subGroups = app.groups.filter { group ->
                group.name.startsWith(category.name) && usedGroups.none { it === group }
            }
            if (subGroups.isEmpty()) {
                null
            } else {
                usedGroups.addAll(subGroups)
                app.copy(groups = subGroups)
            }
        }
    }

    /**
     * 按规则组名称匹配所属类别。
     *
     * @param groupName 规则组名称
     * @return 匹配到的类别，未匹配时返回 null
     * @author Joker.X
     */
    fun getCategory(groupName: String): RawCategory? =
        categories.find { groupName.startsWith(it.name) }

    /**
     * 规则类别。
     *
     * @param key 类别键，在订阅内唯一
     * @param name 类别名称，同时作为规则组归类前缀
     * @param enable 类别启用状态
     * @param desc 类别说明
     * @author Joker.X
     */
    @Serializable
    data class RawCategory(
        val key: Int,
        val name: String,
        val enable: Boolean? = null,
        val desc: String? = null,
    )

    /**
     * 应用及其规则组。
     *
     * @param id 应用包名
     * @param name 应用名称
     * @param groups 该应用的规则组
     * @author Joker.X
     */
    @Serializable
    data class RawApp(
        val id: String,
        val name: String? = null,
        val groups: List<RawAppGroup> = emptyList(),
    )

    /**
     * 点击位置表达式。
     *
     * 各字段为数学表达式，支持 `left`、`top`、`width`、`height`、`screenWidth`、
     * `screenHeight`、`random` 等变量，横向取 `left`/`right`/`x` 首个非空值，
     * 纵向取 `top`/`bottom`/`y` 首个非空值。
     *
     * @param left 距左边界表达式
     * @param top 距上边界表达式
     * @param right 距右边界表达式
     * @param bottom 距下边界表达式
     * @param x 绝对横坐标表达式
     * @param y 绝对纵坐标表达式
     * @author Joker.X
     */
    @Serializable
    data class Position(
        val left: String? = null,
        val top: String? = null,
        val right: String? = null,
        val bottom: String? = null,
        val x: String? = null,
        val y: String? = null,
    ) {
        private val leftExp by lazy { getExpression(left) }
        private val topExp by lazy { getExpression(top) }
        private val rightExp by lazy { getExpression(right) }
        private val bottomExp by lazy { getExpression(bottom) }
        private val xExp by lazy { getExpression(x) }
        private val yExp by lazy { getExpression(y) }

        private val xArr by lazy { arrayOf(leftExp, rightExp, xExp) }
        private val yArr by lazy { arrayOf(topExp, bottomExp, yExp) }

        /** 位置表达式是否合法，横纵坐标各需至少一个有效表达式。 */
        val isValid by lazy { xArr.any { it != null } && yArr.any { it != null } }

        /**
         * 在指定节点边界内计算点击坐标。
         *
         * 横向优先取 `left`（左偏移）、`right`（右偏移）、`x`（绝对坐标），
         * 纵向优先取 `top`、`bottom`、`y`。
         *
         * @param rect 目标节点的屏幕边界
         * @return 计算出的屏幕坐标，表达式非法或求值失败时返回 null
         * @author Joker.X
         */
        fun calc(rect: Rect): Pair<Float, Float>? {
            if (!isValid) return null
            xArr.forEach { setVariables(it, rect) }
            yArr.forEach { setVariables(it, rect) }
            try {
                val x0 = xArr.first { it != null }!!.evaluate().toFloat()
                val y0 = yArr.first { it != null }!!.evaluate().toFloat()
                val x = when {
                    leftExp != null -> rect.left + x0
                    rightExp != null -> rect.right - x0
                    xExp != null -> x0
                    else -> null
                }
                val y = when {
                    topExp != null -> rect.top + y0
                    bottomExp != null -> rect.bottom - y0
                    yExp != null -> y0
                    else -> null
                }
                if (x != null && y != null) return x to y
            } catch (e: Exception) {
                // 表达式可能包含除零等运行时错误
                AppLogger.d("Position 求值失败", e)
            }
            return null
        }
    }

    /**
     * 滑动动作参数。
     *
     * @param start 起点位置
     * @param end 终点位置
     * @param duration 滑动时长，单位毫秒
     * @author Joker.X
     */
    @Serializable
    data class SwipeArg(
        val start: Position,
        val end: Position? = null,
        val duration: Long,
    )

    /**
     * 字符串匹配器。
     *
     * @param pattern 正则表达式
     * @param include 必须包含的取值
     * @param exclude 必须排除的取值
     * @author Joker.X
     */
    @Serializable
    data class StringMatcher(
        val pattern: String? = null,
        val include: List<String>? = null,
        val exclude: List<String>? = null,
    ) {
        private val patternRegex by lazy { pattern?.let { runCatching { Regex(it) }.getOrNull() } }

        /**
         * 判断取值是否命中匹配器。
         *
         * @param value 待校验取值
         * @return 命中时为 true
         * @author Joker.X
         */
        fun match(value: String?): Boolean {
            if (value == null) return false
            if (exclude?.contains(value) == true) return false
            if (include?.contains(value) == false) return false
            if (patternRegex?.matches(value) == false) return false
            return true
        }
    }

    /**
     * 整数匹配器。
     *
     * @param minimum 最小值
     * @param maximum 最大值
     * @param include 必须包含的取值
     * @param exclude 必须排除的取值
     * @author Joker.X
     */
    @Serializable
    data class IntegerMatcher(
        val minimum: Int? = null,
        val maximum: Int? = null,
        val include: List<Int>? = null,
        val exclude: List<Int>? = null,
    ) {
        /**
         * 判断取值是否命中匹配器。
         *
         * @param value 待校验取值
         * @return 命中时为 true
         * @author Joker.X
         */
        fun match(value: Int?): Boolean {
            if (value == null) return false
            if (exclude?.contains(value) == true) return false
            if (include?.contains(value) == false) return false
            if (minimum != null && value < minimum) return false
            if (maximum != null && value > maximum) return false
            return true
        }
    }

    /** 规则与规则组共有的通用字段。 */
    sealed interface RawCommonProps {
        /** 执行冷却，单位毫秒 */
        val actionCd: Long?

        /** 执行延迟，单位毫秒 */
        val actionDelay: Long?

        /** 是否启用快速查询 */
        val fastQuery: Boolean?

        /** 是否从根节点开始匹配 */
        val matchRoot: Boolean?

        /** 匹配延迟，单位毫秒 */
        val matchDelay: Long?

        /** 匹配有效时长，单位毫秒 */
        val matchTime: Long?

        /** 最大执行次数 */
        val actionMaximum: Int?

        /** 匹配状态重置时机 */
        val resetMatch: String?

        /** 共享执行冷却的规则键 */
        val actionCdKey: Int?

        /** 共享执行次数的规则键 */
        val actionMaximumKey: Int?

        /** 执行顺序，数值越小越靠前 */
        val order: Int?

        /** 强制触发时长，单位毫秒 */
        val forcedTime: Long?

        /** 快照地址 */
        val snapshotUrls: List<String>?

        /** 排除的快照地址 */
        val excludeSnapshotUrls: List<String>?

        /** 示例地址 */
        val exampleUrls: List<String>?

        /** 优先级时长，单位毫秒 */
        val priorityTime: Long?

        /** 优先级内最大执行次数 */
        val priorityActionMaximum: Int?
    }

    /** 点击与滑动共有的位置字段。 */
    interface LocationProps {
        /** 点击位置表达式 */
        val position: Position?

        /** 滑动参数 */
        val swipeArg: SwipeArg?
    }

    /** 规则字段。 */
    sealed interface RawRuleProps : RawCommonProps, LocationProps {
        /** 规则名称 */
        val name: String?

        /** 规则键 */
        val key: Int?

        /** 需要提前触发的规则键 */
        val preKeys: List<Int>?

        /** 动作名称 */
        val action: String?

        /** 必须全部命中的选择器 */
        val matches: List<String>?

        /** 至少命中一个的选择器 */
        val anyMatches: List<String>?

        /** 必须不命中的选择器 */
        val excludeMatches: List<String>?

        /** 全部不可命中的选择器 */
        val excludeAllMatches: List<String>?

        /**
         * 收集该规则的全部选择器文本。
         *
         * @return 选择器文本列表
         * @author Joker.X
         */
        fun getAllSelectorStrings(): List<String> =
            listOfNotNull(matches, excludeMatches, anyMatches, excludeAllMatches).flatten()
    }

    /** 规则组字段。 */
    sealed interface RawGroupProps : RawCommonProps {
        /** 规则组名称 */
        val name: String

        /** 规则组键 */
        val key: Int

        /** 规则组说明 */
        val desc: String?

        /** 启用状态 */
        val enable: Boolean?

        /** 作用域规则组键 */
        val scopeKeys: List<Int>?

        /** 规则列表 */
        val rules: List<RawRuleProps>

        /** 选择器编译缓存，键为选择器文本 */
        val cacheMap: MutableMap<String, Selector?>

        /** 规则组非法原因，合法时为 null */
        val errorDesc: String?

        /** 规则组是否全部选择器合法 */
        val valid: Boolean

        /** 规则组及其规则的示例地址 */
        val allExampleUrls: List<String>

        /** 规则组类型 */
        val groupType: Int
            get() = when (this) {
                is RawAppGroup -> RuleGroupType.App
                is RawGlobalGroup -> RuleGroupType.Global
            }
    }

    /** 应用规则的界面与版本约束。 */
    sealed interface RawAppRuleProps {
        /** 生效界面 */
        val activityIds: List<String>?

        /** 排除界面 */
        val excludeActivityIds: List<String>?

        /** 生效版本号范围 */
        val versionCode: IntegerMatcher?

        /** 生效版本名匹配 */
        val versionName: StringMatcher?
    }

    /** 全局规则的作用范围。 */
    sealed interface RawGlobalRuleProps {
        /** 是否匹配任意应用 */
        val matchAnyApp: Boolean?

        /** 是否匹配系统应用 */
        val matchSystemApp: Boolean?

        /** 是否匹配桌面 */
        val matchLauncher: Boolean?

        /** 规则级应用例外 */
        val apps: List<RawGlobalApp>?
    }

    /**
     * 全局规则组。
     *
     * @param key 规则组键，在订阅内唯一
     * @param name 规则组名称
     * @param desc 规则组说明
     * @param enable 启用状态
     * @param scopeKeys 作用域键
     * @param rules 规则列表
     * @param apps 规则组级应用配置
     * @param disableIfAppGroupMatch 命中指定应用规则组时禁用本全局规则组
     * @author Joker.X
     */
    @Serializable
    data class RawGlobalGroup(
        override val key: Int,
        override val name: String,
        override val desc: String? = null,
        override val enable: Boolean? = null,
        override val scopeKeys: List<Int>? = null,
        override val actionCd: Long? = null,
        override val actionDelay: Long? = null,
        override val fastQuery: Boolean? = null,
        override val matchRoot: Boolean? = null,
        override val matchDelay: Long? = null,
        override val matchTime: Long? = null,
        override val actionMaximum: Int? = null,
        override val resetMatch: String? = null,
        override val actionCdKey: Int? = null,
        override val actionMaximumKey: Int? = null,
        override val priorityTime: Long? = null,
        override val priorityActionMaximum: Int? = null,
        override val order: Int? = null,
        override val forcedTime: Long? = null,
        override val snapshotUrls: List<String>? = null,
        override val excludeSnapshotUrls: List<String>? = null,
        override val exampleUrls: List<String>? = null,
        override val matchAnyApp: Boolean? = null,
        override val matchSystemApp: Boolean? = null,
        override val matchLauncher: Boolean? = null,
        val disableIfAppGroupMatch: String? = null,
        override val rules: List<RawGlobalRule> = emptyList(),
        override val apps: List<RawGlobalApp>? = null,
    ) : RawGroupProps, RawGlobalRuleProps {
        override val cacheMap by lazy { HashMap<String, Selector?>() }
        override val errorDesc by lazy { getErrorDesc() }
        override val valid by lazy { errorDesc == null }
        override val allExampleUrls by lazy {
            ((exampleUrls ?: emptyList()) + rules.flatMap { rule ->
                rule.exampleUrls ?: emptyList()
            }).distinct()
        }

        /** 应用包名到启用状态的映射，规则与应用声明冲突时不下发该应用。 */
        val appIdEnable: Map<String, Boolean> by lazy {
            if (rules.all { rule -> rule.apps.isNullOrEmpty() }) {
                apps?.associate { app -> app.id to (app.enable ?: true) } ?: emptyMap()
            } else {
                val allIds = mutableSetOf<String>()
                apps?.forEach { app -> allIds.add(app.id) }
                rules.forEach { rule -> rule.apps?.forEach { app -> allIds.add(app.id) } }
                val dataMap = mutableMapOf<String, Boolean>()
                allIds.forEach forEachId@{ id ->
                    var value: Boolean? = null
                    rules.forEach { rule ->
                        val item = (rule.apps ?: apps)?.find { it.id == id } ?: return@forEachId
                        if (value == null) {
                            value = item.enable
                        } else if (value != item.enable) {
                            return@forEachId
                        }
                    }
                    if (value != null) dataMap[id] = value
                }
                dataMap
            }
        }
    }

    /**
     * 全局规则。
     *
     * @param key 规则键
     * @param name 规则名称
     * @param action 动作名称
     * @param matches 选择器列表
     * @param apps 规则级应用配置
     * @author Joker.X
     */
    @Serializable
    data class RawGlobalRule(
        override val key: Int? = null,
        override val name: String? = null,
        override val actionCd: Long? = null,
        override val actionDelay: Long? = null,
        override val fastQuery: Boolean? = null,
        override val matchRoot: Boolean? = null,
        override val matchDelay: Long? = null,
        override val matchTime: Long? = null,
        override val actionMaximum: Int? = null,
        override val resetMatch: String? = null,
        override val actionCdKey: Int? = null,
        override val actionMaximumKey: Int? = null,
        override val priorityTime: Long? = null,
        override val priorityActionMaximum: Int? = null,
        override val order: Int? = null,
        override val forcedTime: Long? = null,
        override val snapshotUrls: List<String>? = null,
        override val excludeSnapshotUrls: List<String>? = null,
        override val exampleUrls: List<String>? = null,
        override val preKeys: List<Int>? = null,
        override val action: String? = null,
        override val position: Position? = null,
        override val swipeArg: SwipeArg? = null,
        override val matches: List<String>? = null,
        override val excludeMatches: List<String>? = null,
        override val excludeAllMatches: List<String>? = null,
        override val anyMatches: List<String>? = null,
        override val matchAnyApp: Boolean? = null,
        override val matchSystemApp: Boolean? = null,
        override val matchLauncher: Boolean? = null,
        override val apps: List<RawGlobalApp>? = null,
    ) : RawRuleProps, RawGlobalRuleProps

    /**
     * 全局规则中的应用配置。
     *
     * @param id 应用包名
     * @param enable 该应用下是否启用
     * @param activityIds 生效界面
     * @param excludeActivityIds 排除界面
     * @author Joker.X
     */
    @Serializable
    data class RawGlobalApp(
        val id: String,
        val enable: Boolean? = null,
        override val activityIds: List<String>? = null,
        override val excludeActivityIds: List<String>? = null,
        override val versionCode: IntegerMatcher? = null,
        override val versionName: StringMatcher? = null,
    ) : RawAppRuleProps

    /**
     * 应用规则组。
     *
     * @param key 规则组键，在订阅内唯一
     * @param name 规则组名称
     * @param desc 规则组说明
     * @param enable 启用状态
     * @param activityIds 生效界面
     * @param excludeActivityIds 排除界面
     * @param rules 规则列表
     * @author Joker.X
     */
    @Serializable
    data class RawAppGroup(
        override val key: Int,
        override val name: String,
        override val desc: String? = null,
        override val enable: Boolean? = null,
        override val scopeKeys: List<Int>? = null,
        override val actionCdKey: Int? = null,
        override val actionMaximumKey: Int? = null,
        override val actionCd: Long? = null,
        override val actionDelay: Long? = null,
        override val fastQuery: Boolean? = null,
        override val matchRoot: Boolean? = null,
        override val actionMaximum: Int? = null,
        override val priorityTime: Long? = null,
        override val priorityActionMaximum: Int? = null,
        override val order: Int? = null,
        override val forcedTime: Long? = null,
        override val matchDelay: Long? = null,
        override val matchTime: Long? = null,
        override val resetMatch: String? = null,
        override val snapshotUrls: List<String>? = null,
        override val excludeSnapshotUrls: List<String>? = null,
        override val exampleUrls: List<String>? = null,
        override val activityIds: List<String>? = null,
        override val excludeActivityIds: List<String>? = null,
        override val rules: List<RawAppRule> = emptyList(),
        override val versionCode: IntegerMatcher? = null,
        override val versionName: StringMatcher? = null,
        val ignoreGlobalGroupMatch: Boolean? = null,
    ) : RawGroupProps, RawAppRuleProps {
        override val cacheMap by lazy { HashMap<String, Selector?>() }
        override val errorDesc by lazy { getErrorDesc() }
        override val valid by lazy { errorDesc == null }
        override val allExampleUrls by lazy {
            ((exampleUrls ?: emptyList()) + rules.flatMap { rule ->
                rule.exampleUrls ?: emptyList()
            }).distinct()
        }
    }

    /**
     * 应用规则。
     *
     * @param key 规则键
     * @param name 规则名称
     * @param action 动作名称
     * @param matches 选择器列表
     * @author Joker.X
     */
    @Serializable
    data class RawAppRule(
        override val key: Int? = null,
        override val name: String? = null,
        override val preKeys: List<Int>? = null,
        override val action: String? = null,
        override val position: Position? = null,
        override val swipeArg: SwipeArg? = null,
        override val matches: List<String>? = null,
        override val excludeMatches: List<String>? = null,
        override val excludeAllMatches: List<String>? = null,
        override val anyMatches: List<String>? = null,
        override val actionCdKey: Int? = null,
        override val actionMaximumKey: Int? = null,
        override val actionCd: Long? = null,
        override val actionDelay: Long? = null,
        override val fastQuery: Boolean? = null,
        override val matchRoot: Boolean? = null,
        override val actionMaximum: Int? = null,
        override val priorityTime: Long? = null,
        override val priorityActionMaximum: Int? = null,
        override val order: Int? = null,
        override val forcedTime: Long? = null,
        override val matchDelay: Long? = null,
        override val matchTime: Long? = null,
        override val resetMatch: String? = null,
        override val snapshotUrls: List<String>? = null,
        override val excludeSnapshotUrls: List<String>? = null,
        override val exampleUrls: List<String>? = null,
        override val activityIds: List<String>? = null,
        override val excludeActivityIds: List<String>? = null,
        override val versionCode: IntegerMatcher? = null,
        override val versionName: StringMatcher? = null,
    ) : RawRuleProps, RawAppRuleProps

    companion object {

        /**
         * 编译规则组的全部选择器，返回首个错误原因。
         *
         * 合法选择器会写入规则组的 [RawGroupProps.cacheMap]，供匹配阶段复用编译结果。
         *
         * @return 非法原因，全部合法时返回 null
         * @author Joker.X
         */
        private fun RawGroupProps.getErrorDesc(): String? {
            rules.flatMap { rule -> rule.getAllSelectorStrings() }.forEach { source ->
                val selector = when (val result = Selector.compile(source)) {
                    is SelectorCompileResult.Success -> result.value
                    is SelectorCompileResult.Failure -> {
                        AppLogger.d("非法选择器", source, result.error.message)
                        return "非法选择器\n$source\n${result.error.message}"
                    }
                }
                when (val result = selector.validateType(ruleSelectorTypeModel)) {
                    is SelectorTypeResult.Success -> cacheMap[source] = result.value
                    is SelectorTypeResult.Failure -> {
                        AppLogger.d("非法选择器", source, result.error.message)
                        return "非法选择器\n$source\n${result.error.message}"
                    }
                }
            }
            rules.forEach { rule ->
                if (rule.position?.isValid == false) return "非法位置:${rule.position}"
            }
            return null
        }

        /** 位置表达式可用的预置变量。 */
        private val preFillExpVars = arrayOf(
            "left",
            "top",
            "right",
            "bottom",
            "width",
            "height",
            "random",
            "screenWidth",
            "screenHeight",
        )

        /**
         * 为位置表达式注入节点边界与屏幕尺寸变量。
         *
         * @param exp 位置表达式
         * @param rect 目标节点边界
         * @author Joker.X
         */
        private fun setVariables(exp: Expression?, rect: Rect) {
            if (exp == null) return
            exp.setVariable("left", rect.left.toDouble())
            exp.setVariable("top", rect.top.toDouble())
            exp.setVariable("right", rect.right.toDouble())
            exp.setVariable("bottom", rect.bottom.toDouble())
            exp.setVariable("width", rect.width().toDouble())
            exp.setVariable("height", rect.height().toDouble())
            exp.setVariable("random", Math.random())
            exp.setVariable("screenWidth", ScreenMetrics.getScreenWidth().toDouble())
            exp.setVariable("screenHeight", ScreenMetrics.getScreenHeight().toDouble())
        }

        /**
         * 编译位置表达式。
         *
         * @param value 表达式文本
         * @return 编译后的表达式，非法表达式返回 null
         * @author Joker.X
         */
        private fun getExpression(value: String?): Expression? {
            if (value == null) return null
            return try {
                ExpressionBuilder(value).variables(*preFillExpVars).build().apply {
                    preFillExpVars.forEach { variable ->
                        // 预填充占位值用于表达式合法性校验
                        setVariable(variable, 0.0)
                    }
                }.let { expression ->
                    if (expression.validate().isValid) expression else null
                }
            } catch (e: Exception) {
                AppLogger.d("位置表达式编译失败", value, e)
                null
            }
        }

        /**
         * 解析订阅文本。
         *
         * 默认按 JSON5 解析以兼容 gkd 订阅文件，同时容忍标准 JSON 内容。
         *
         * @param source 订阅文本内容
         * @param json5 是否启用 JSON5 解析
         * @return 解析后的订阅数据
         * @throws IllegalArgumentException 当文本结构缺失必要字段时抛出
         * @author Joker.X
         */
        fun parse(source: String, json5: Boolean = true): RawSubscription {
            val element = if (json5) {
                Json5.parseToJsonElement(source)
            } else {
                kotlinx.serialization.json.Json.parseToJsonElement(source)
            }
            return jsonToSubscription(element.jsonObject)
        }

        /**
         * 将 JSON 对象转换为订阅数据。
         *
         * @param rootJson 订阅根对象
         * @return 订阅数据
         * @author Joker.X
         */
        private fun jsonToSubscription(rootJson: JsonObject): RawSubscription {
            val id = getLong(rootJson, "id")
                ?: error("订阅缺少 id 字段")
            val name = getString(rootJson, "name")
                ?: error("订阅缺少 name 字段")
            val version = getInt(rootJson, "version")
                ?: error("订阅缺少 version 字段")
            return RawSubscription(
                id = id,
                name = name,
                version = version,
                author = getString(rootJson, "author"),
                updateUrl = getString(rootJson, "updateUrl"),
                supportUri = getString(rootJson, "supportUri"),
                checkUpdateUrl = getString(rootJson, "checkUpdateUrl"),
                // 不能过滤掉没有规则组的应用：编辑模式里「添加应用」得到的正是这种空应用，
                // 一旦在解析阶段丢弃，界面会一直显示 0 应用，下一次写盘还会把它从正文里抹掉。
                apps = rootJson["apps"]?.jsonArray.orEmpty()
                    .mapNotNull { runCatching { jsonToApp(it.jsonObject) }.getOrNull() }
                    .distinctBy { it.id },
                categories = rootJson["categories"]?.jsonArray.orEmpty()
                    .mapNotNull { runCatching { jsonToCategory(it.jsonObject) }.getOrNull() }
                    .filter { it.name.isNotEmpty() }
                    .distinctBy { it.key },
                globalGroups = rootJson["globalGroups"]?.jsonArray.orEmpty()
                    .mapNotNull { runCatching { jsonToGlobalGroup(it.jsonObject) }.getOrNull() }
                    .distinctBy { it.key },
            )
        }

        /**
         * 解析规则类别。
         *
         * @param jsonObject 类别对象
         * @return 规则类别
         * @author Joker.X
         */
        private fun jsonToCategory(jsonObject: JsonObject): RawCategory {
            return RawCategory(
                key = getInt(jsonObject, "key") ?: error("类别缺少 key 字段"),
                name = getString(jsonObject, "name") ?: error("类别缺少 name 字段"),
                enable = getBoolean(jsonObject, "enable"),
                desc = getString(jsonObject, "desc"),
            )
        }

        /**
         * 解析应用及其规则组。
         *
         * @param jsonObject 应用对象
         * @return 应用数据
         * @author Joker.X
         */
        private fun jsonToApp(jsonObject: JsonObject): RawApp {
            val id = getString(jsonObject, "id") ?: error("应用缺少 id 字段")
            return RawApp(
                id = id,
                name = getString(jsonObject, "name"),
                // 规则组允许写成标量、对象或数组三种压缩形式，统一折叠后再解析
                groups = jsonObject.foldArrayField("groups")
                    .mapNotNull { runCatching { jsonToAppGroup(it.asRawGroupObject()) }.getOrNull() }
                    .distinctBy { it.key },
            )
        }

        /**
         * 解析应用规则组。
         *
         * @param jsonObject 规则组对象
         * @return 应用规则组
         * @author Joker.X
         */
        private fun jsonToAppGroup(jsonObject: JsonObject): RawAppGroup {
            return RawAppGroup(
                key = getInt(jsonObject, "key") ?: error("规则组缺少 key 字段"),
                name = getString(jsonObject, "name") ?: error("规则组缺少 name 字段"),
                desc = getString(jsonObject, "desc"),
                enable = getBoolean(jsonObject, "enable"),
                scopeKeys = getIntArray(jsonObject, "scopeKeys"),
                actionCdKey = getInt(jsonObject, "actionCdKey"),
                actionMaximumKey = getInt(jsonObject, "actionMaximumKey"),
                // 兼容旧字段 cd / delay
                actionCd = getLong(jsonObject, "actionCd") ?: getLong(jsonObject, "cd"),
                actionDelay = getLong(jsonObject, "actionDelay") ?: getLong(jsonObject, "delay"),
                fastQuery = getBoolean(jsonObject, "fastQuery"),
                matchRoot = getBoolean(jsonObject, "matchRoot"),
                actionMaximum = getInt(jsonObject, "actionMaximum"),
                priorityTime = getLong(jsonObject, "priorityTime"),
                priorityActionMaximum = getInt(jsonObject, "priorityActionMaximum"),
                order = getInt(jsonObject, "order"),
                forcedTime = getLong(jsonObject, "forcedTime"),
                matchDelay = getLong(jsonObject, "matchDelay"),
                matchTime = getLong(jsonObject, "matchTime"),
                resetMatch = getString(jsonObject, "resetMatch"),
                snapshotUrls = getStringArray(jsonObject, "snapshotUrls"),
                excludeSnapshotUrls = getStringArray(jsonObject, "excludeSnapshotUrls"),
                exampleUrls = getStringArray(jsonObject, "exampleUrls"),
                activityIds = getStringArray(jsonObject, "activityIds"),
                excludeActivityIds = getStringArray(jsonObject, "excludeActivityIds"),
                rules = jsonObject.foldArrayField("rules")
                    .mapNotNull { runCatching { jsonToAppRule(it.asRawRuleObject()) }.getOrNull() }
                    .distinctByOrKeepNull { it.key },
                versionCode = getCompatVersionCode(jsonObject),
                versionName = getCompatVersionName(jsonObject),
                ignoreGlobalGroupMatch = getBoolean(jsonObject, "ignoreGlobalGroupMatch"),
            )
        }

        /**
         * 解析应用规则。
         *
         * @param jsonObject 规则对象
         * @return 应用规则
         * @author Joker.X
         */
        private fun jsonToAppRule(jsonObject: JsonObject): RawAppRule {
            return RawAppRule(
                key = getInt(jsonObject, "key"),
                name = getString(jsonObject, "name"),
                preKeys = getIntArray(jsonObject, "preKeys"),
                action = getString(jsonObject, "action"),
                position = getPosition(jsonObject["position"]),
                swipeArg = getSwipeArg(jsonObject["swipeArg"]),
                matches = getStringArray(jsonObject, "matches"),
                excludeMatches = getStringArray(jsonObject, "excludeMatches"),
                excludeAllMatches = getStringArray(jsonObject, "excludeAllMatches"),
                anyMatches = getStringArray(jsonObject, "anyMatches"),
                actionCdKey = getInt(jsonObject, "actionCdKey"),
                actionMaximumKey = getInt(jsonObject, "actionMaximumKey"),
                actionCd = getLong(jsonObject, "actionCd") ?: getLong(jsonObject, "cd"),
                actionDelay = getLong(jsonObject, "actionDelay") ?: getLong(jsonObject, "delay"),
                fastQuery = getBoolean(jsonObject, "fastQuery"),
                matchRoot = getBoolean(jsonObject, "matchRoot"),
                actionMaximum = getInt(jsonObject, "actionMaximum"),
                priorityTime = getLong(jsonObject, "priorityTime"),
                priorityActionMaximum = getInt(jsonObject, "priorityActionMaximum"),
                order = getInt(jsonObject, "order"),
                forcedTime = getLong(jsonObject, "forcedTime"),
                matchDelay = getLong(jsonObject, "matchDelay"),
                matchTime = getLong(jsonObject, "matchTime"),
                resetMatch = getString(jsonObject, "resetMatch"),
                snapshotUrls = getStringArray(jsonObject, "snapshotUrls"),
                excludeSnapshotUrls = getStringArray(jsonObject, "excludeSnapshotUrls"),
                exampleUrls = getStringArray(jsonObject, "exampleUrls"),
                activityIds = getStringArray(jsonObject, "activityIds"),
                excludeActivityIds = getStringArray(jsonObject, "excludeActivityIds"),
                versionCode = getCompatVersionCode(jsonObject),
                versionName = getCompatVersionName(jsonObject),
            )
        }

        /**
         * 解析全局规则组。
         *
         * @param jsonObject 规则组对象
         * @return 全局规则组
         * @author Joker.X
         */
        private fun jsonToGlobalGroup(jsonObject: JsonObject): RawGlobalGroup {
            return RawGlobalGroup(
                key = getInt(jsonObject, "key") ?: error("规则组缺少 key 字段"),
                name = getString(jsonObject, "name") ?: error("规则组缺少 name 字段"),
                desc = getString(jsonObject, "desc"),
                enable = getBoolean(jsonObject, "enable"),
                scopeKeys = getIntArray(jsonObject, "scopeKeys"),
                actionCd = getLong(jsonObject, "actionCd"),
                actionDelay = getLong(jsonObject, "actionDelay"),
                fastQuery = getBoolean(jsonObject, "fastQuery"),
                matchRoot = getBoolean(jsonObject, "matchRoot"),
                matchDelay = getLong(jsonObject, "matchDelay"),
                matchTime = getLong(jsonObject, "matchTime"),
                actionMaximum = getInt(jsonObject, "actionMaximum"),
                resetMatch = getString(jsonObject, "resetMatch"),
                actionCdKey = getInt(jsonObject, "actionCdKey"),
                actionMaximumKey = getInt(jsonObject, "actionMaximumKey"),
                priorityTime = getLong(jsonObject, "priorityTime"),
                priorityActionMaximum = getInt(jsonObject, "priorityActionMaximum"),
                order = getInt(jsonObject, "order"),
                forcedTime = getLong(jsonObject, "forcedTime"),
                snapshotUrls = getStringArray(jsonObject, "snapshotUrls"),
                excludeSnapshotUrls = getStringArray(jsonObject, "excludeSnapshotUrls"),
                exampleUrls = getStringArray(jsonObject, "exampleUrls"),
                matchAnyApp = getBoolean(jsonObject, "matchAnyApp"),
                matchSystemApp = getBoolean(jsonObject, "matchSystemApp"),
                matchLauncher = getBoolean(jsonObject, "matchLauncher"),
                disableIfAppGroupMatch = getString(jsonObject, "disableIfAppGroupMatch"),
                rules = jsonObject.foldArrayField("rules")
                    .mapNotNull { runCatching { jsonToGlobalRule(it.asRawRuleObject()) }.getOrNull() }
                    .distinctByOrKeepNull { it.key },
                apps = jsonObject["apps"]?.jsonArray.orEmpty()
                    .mapNotNull { runCatching { jsonToGlobalApp(it.jsonObject) }.getOrNull() }
                    .distinctBy { it.id },
            )
        }

        /**
         * 解析全局规则。
         *
         * @param jsonObject 规则对象
         * @return 全局规则
         * @author Joker.X
         */
        private fun jsonToGlobalRule(jsonObject: JsonObject): RawGlobalRule {
            return RawGlobalRule(
                key = getInt(jsonObject, "key"),
                name = getString(jsonObject, "name"),
                actionCd = getLong(jsonObject, "actionCd"),
                actionDelay = getLong(jsonObject, "actionDelay"),
                fastQuery = getBoolean(jsonObject, "fastQuery"),
                matchRoot = getBoolean(jsonObject, "matchRoot"),
                matchDelay = getLong(jsonObject, "matchDelay"),
                matchTime = getLong(jsonObject, "matchTime"),
                actionMaximum = getInt(jsonObject, "actionMaximum"),
                resetMatch = getString(jsonObject, "resetMatch"),
                actionCdKey = getInt(jsonObject, "actionCdKey"),
                actionMaximumKey = getInt(jsonObject, "actionMaximumKey"),
                priorityTime = getLong(jsonObject, "priorityTime"),
                priorityActionMaximum = getInt(jsonObject, "priorityActionMaximum"),
                order = getInt(jsonObject, "order"),
                forcedTime = getLong(jsonObject, "forcedTime"),
                snapshotUrls = getStringArray(jsonObject, "snapshotUrls"),
                excludeSnapshotUrls = getStringArray(jsonObject, "excludeSnapshotUrls"),
                exampleUrls = getStringArray(jsonObject, "exampleUrls"),
                preKeys = getIntArray(jsonObject, "preKeys"),
                action = getString(jsonObject, "action"),
                position = getPosition(jsonObject["position"]),
                swipeArg = getSwipeArg(jsonObject["swipeArg"]),
                matches = getStringArray(jsonObject, "matches"),
                excludeMatches = getStringArray(jsonObject, "excludeMatches"),
                excludeAllMatches = getStringArray(jsonObject, "excludeAllMatches"),
                anyMatches = getStringArray(jsonObject, "anyMatches"),
                matchAnyApp = getBoolean(jsonObject, "matchAnyApp"),
                matchSystemApp = getBoolean(jsonObject, "matchSystemApp"),
                matchLauncher = getBoolean(jsonObject, "matchLauncher"),
                apps = jsonObject["apps"]?.jsonArray.orEmpty()
                    .mapNotNull { runCatching { jsonToGlobalApp(it.jsonObject) }.getOrNull() }
                    .distinctBy { it.id },
            )
        }

        /**
         * 解析全局规则中的应用配置。
         *
         * @param jsonObject 应用配置对象
         * @return 全局应用配置
         * @author Joker.X
         */
        private fun jsonToGlobalApp(jsonObject: JsonObject): RawGlobalApp {
            return RawGlobalApp(
                id = getString(jsonObject, "id") ?: error("应用配置缺少 id 字段"),
                enable = getBoolean(jsonObject, "enable"),
                activityIds = getStringArray(jsonObject, "activityIds"),
                excludeActivityIds = getStringArray(jsonObject, "excludeActivityIds"),
                versionCode = getCompatVersionCode(jsonObject),
                versionName = getCompatVersionName(jsonObject),
            )
        }

        /**
         * 解析点击位置。
         *
         * @param element 位置元素
         * @return 位置数据，元素非对象时返回 null
         * @author Joker.X
         */
        private fun getPosition(element: JsonElement?): Position? {
            val jsonObject = element as? JsonObject ?: return null
            return Position(
                left = getString(jsonObject, "left"),
                top = getString(jsonObject, "top"),
                right = getString(jsonObject, "right"),
                bottom = getString(jsonObject, "bottom"),
                x = getString(jsonObject, "x"),
                y = getString(jsonObject, "y"),
            )
        }

        /**
         * 解析滑动参数。
         *
         * @param element 滑动元素
         * @return 滑动参数，元素非对象或缺少起点/时长时返回 null
         * @author Joker.X
         */
        private fun getSwipeArg(element: JsonElement?): SwipeArg? {
            val jsonObject = element as? JsonObject ?: return null
            val start = getPosition(jsonObject["start"]) ?: return null
            val duration = getLong(jsonObject, "duration") ?: return null
            return SwipeArg(
                start = start,
                end = getPosition(jsonObject["end"]),
                duration = duration,
            )
        }

        /**
         * 把可折叠字段统一读成元素数组。
         *
         * gkd 订阅允许 `groups`、`rules` 写成标量、对象或数组三种形式，
         * 这里先折叠成数组，元素的具体包装由 [asRawGroupObject] 与 [asRawRuleObject] 决定。
         *
         * @param key 字段名
         * @return 字段元素列表，字段缺失或为 null 时返回空列表
         * @author Joker.X
         */
        private fun JsonObject.foldArrayField(key: String): List<JsonElement> =
            when (val element = this[key]) {
                null, JsonNull -> emptyList()
                is JsonArray -> element.toList()
                else -> listOf(element)
            }

        /**
         * 把规则元素统一包装成规则对象。
         *
         * 标量或数组形式的规则等价于只声明 `matches`，与 gkd 的压缩写法一致。
         *
         * @return 规则对象
         * @throws IllegalArgumentException 规则元素为 null 时抛出
         * @author Joker.X
         */
        private fun JsonElement.asRawRuleObject(): JsonObject = when (this) {
            is JsonObject -> this
            JsonNull -> error("规则内容不能为空")
            else -> JsonObject(mapOf("matches" to this))
        }

        /**
         * 把规则组元素统一包装成规则组对象。
         *
         * 标量或数组形式的规则组等价于只声明 `rules`，与 gkd 的压缩写法一致。
         *
         * @return 规则组对象
         * @throws IllegalArgumentException 规则组元素为 null 时抛出
         * @author Joker.X
         */
        private fun JsonElement.asRawGroupObject(): JsonObject = when (this) {
            is JsonObject -> this
            JsonNull -> error("规则组内容不能为空")
            else -> JsonObject(mapOf("rules" to this))
        }

        /**
         * 解析版本号匹配器，兼容旧版 `versionCodes` / `excludeVersionCodes` 字段。
         *
         * @param jsonObject 所属对象
         * @return 版本号匹配器，新旧字段都不存在时返回 null
         * @author Joker.X
         */
        private fun getCompatVersionCode(jsonObject: JsonObject): IntegerMatcher? {
            getIntMatcher(jsonObject, "versionCode")?.let { return it }
            val include = getIntArray(jsonObject, "versionCodes")
            val exclude = getIntArray(jsonObject, "excludeVersionCodes")
            if (include == null && exclude == null) return null
            return IntegerMatcher(include = include, exclude = exclude)
        }

        /**
         * 解析版本名匹配器，兼容旧版 `versionNames` / `excludeVersionNames` 字段。
         *
         * @param jsonObject 所属对象
         * @return 版本名匹配器，新旧字段都不存在时返回 null
         * @author Joker.X
         */
        private fun getCompatVersionName(jsonObject: JsonObject): StringMatcher? {
            getStringMatcher(jsonObject, "versionName")?.let { return it }
            val include = getStringArray(jsonObject, "versionNames")
            val exclude = getStringArray(jsonObject, "excludeVersionNames")
            if (include == null && exclude == null) return null
            return StringMatcher(include = include, exclude = exclude)
        }

        /**
         * 解析整数匹配器。
         *
         * @param jsonObject 所属对象
         * @param key 字段名
         * @return 整数匹配器
         * @author Joker.X
         */
        private fun getIntMatcher(jsonObject: JsonObject, key: String): IntegerMatcher? {
            val element = jsonObject[key] as? JsonObject ?: return null
            return IntegerMatcher(
                minimum = getInt(element, "minimum"),
                maximum = getInt(element, "maximum"),
                include = getIntArray(element, "include"),
                exclude = getIntArray(element, "exclude"),
            )
        }

        /**
         * 解析字符串匹配器。
         *
         * @param jsonObject 所属对象
         * @param key 字段名
         * @return 字符串匹配器
         * @author Joker.X
         */
        private fun getStringMatcher(jsonObject: JsonObject, key: String): StringMatcher? {
            val element = jsonObject[key] as? JsonObject ?: return null
            return StringMatcher(
                pattern = getString(element, "pattern"),
                include = getStringArray(element, "include"),
                exclude = getStringArray(element, "exclude"),
            )
        }

        /**
         * 读取字符串字段。
         *
         * @param jsonObject 所属对象
         * @param key 字段名
         * @return 字符串值，字段缺失或非字符串时返回 null
         * @author Joker.X
         */
        private fun getString(jsonObject: JsonObject, key: String): String? {
            val primitive = jsonObject[key] as? JsonPrimitive ?: return null
            return if (primitive.isString) primitive.content else null
        }

        /**
         * 读取整数字段。
         *
         * @param jsonObject 所属对象
         * @param key 字段名
         * @return 整数值，字段缺失或非数值时返回 null
         * @author Joker.X
         */
        private fun getInt(jsonObject: JsonObject, key: String): Int? {
            val primitive = jsonObject[key] as? JsonPrimitive ?: return null
            return runCatching { primitive.int }.getOrNull()
        }

        /**
         * 读取长整数字段。
         *
         * @param jsonObject 所属对象
         * @param key 字段名
         * @return 长整数值，字段缺失或非数值时返回 null
         * @author Joker.X
         */
        private fun getLong(jsonObject: JsonObject, key: String): Long? {
            val primitive = jsonObject[key] as? JsonPrimitive ?: return null
            return runCatching { primitive.long }.getOrNull()
        }

        /**
         * 读取布尔字段。
         *
         * @param jsonObject 所属对象
         * @param key 字段名
         * @return 布尔值，字段缺失或非布尔时返回 null
         * @author Joker.X
         */
        private fun getBoolean(jsonObject: JsonObject, key: String): Boolean? {
            val primitive = jsonObject[key] as? JsonPrimitive ?: return null
            return runCatching { primitive.boolean }.getOrNull()
        }

        /**
         * 读取整数数组字段，兼容单值写法。
         *
         * @param jsonObject 所属对象
         * @param key 字段名
         * @return 整数列表，字段缺失时返回 null
         * @author Joker.X
         */
        private fun getIntArray(jsonObject: JsonObject, key: String): List<Int>? {
            return when (val element = jsonObject[key]) {
                null, JsonNull -> null
                is JsonArray -> element.mapNotNull { item ->
                    runCatching { item.jsonPrimitive.int }.getOrNull()
                }

                is JsonPrimitive -> runCatching { listOf(element.int) }.getOrNull()
                else -> null
            }
        }

        /**
         * 读取字符串数组字段，兼容单值写法。
         *
         * @param jsonObject 所属对象
         * @param key 字段名
         * @return 字符串列表，字段缺失时返回 null
         * @author Joker.X
         */
        private fun getStringArray(jsonObject: JsonObject, key: String): List<String>? {
            return when (val element = jsonObject[key]) {
                null, JsonNull -> null
                is JsonArray -> element.mapNotNull { item ->
                    (item as? JsonPrimitive)?.content
                }

                is JsonPrimitive -> listOf(element.content)
                else -> null
            }
        }

        /**
         * 按非空键去重，键为空时全部保留。
         *
         * @param selector 键选择器
         * @return 去重后的列表
         * @author Joker.X
         */
        private fun <T> List<T>.distinctByOrKeepNull(selector: (T) -> Any?): List<T> {
            val seen = mutableSetOf<Any>()
            return filter { item ->
                val key = selector(item)
                key == null || seen.add(key)
            }
        }
    }
}
