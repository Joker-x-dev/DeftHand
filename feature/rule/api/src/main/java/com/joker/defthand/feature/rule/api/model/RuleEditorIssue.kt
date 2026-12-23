package com.joker.defthand.feature.rule.api.model

import androidx.annotation.StringRes
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.selector.SourceRange

/**
 * 规则编辑校验问题等级。
 *
 * 等级只表达「是否阻断保存」，并不直接等同错误严重程度。判定依据是**保存后是否会丢数据**：
 * 订阅写回采用结构化解析，落盘后再读会按 key 去重、按字段类型收敛，
 * 因此会让内容静默变化的输入必须阻断，而只影响能否命中的输入只需提示。
 *
 * @author Joker.X
 */
enum class RuleEditorIssueLevel {
    /** 阻断保存：继续保存会导致字段被丢弃或节点被去重。 */
    Error,

    /** 仅提示：内容能原样保存，但规则可能无法命中或取值不合法。 */
    Warning,
    ;

    /** 是否阻断保存。 */
    val isBlocking: Boolean
        get() = this == Error
}

/**
 * 校验问题定位。
 *
 * 页面需要把问题落到具体表单项上，因此除文案外还保留字段名与选择器下标，
 * 便于在对应输入框下方展示红字并滚动定位。
 *
 * @param field 字段标识，按页面字段枚举定位，为空表示作用于整行或整组
 * @param selectorIndex 选择器下标，仅在选择器字段上有意义，为空表示该字段整体
 * @author Joker.X
 */
data class RuleEditorIssueTarget(
    val field: RuleEditorFieldKey? = null,
    val selectorIndex: Int? = null,
)

/**
 * 校验文案中的字段名称引用。
 *
 * 校验器不持有资源上下文，因此把「需要按当前语言解析的字段名」作为参数交给页面解析；
 * 页面渲染时把它替换成对应语言的字段名称，其余参数按原样传入。
 *
 * @param labelResId 字段名称资源 ID
 * @param args 字段名称的格式化参数
 * @author Joker.X
 */
data class RuleEditorLabelRef(
    @StringRes val labelResId: Int,
    val args: List<Any> = emptyList(),
)

/**
 * 规则编辑校验问题。
 *
 * 文案以资源 ID 加格式化参数表达，不在此固化任何一种语言：页面通过 `stringResource`
 * 渲染，校验器本身也不依赖 Android 资源上下文，可以在单元测试里直接断言资源 ID。
 *
 * @param level 问题等级
 * @param messageResId 提示文案资源 ID
 * @param formatArgs 文案格式化参数
 * @param target 问题定位
 * @param range 选择器内的字符区间，用于高亮出错位置
 * @param ruleIndex 组内规则下标，仅在规则组层级的规则校验中有值
 * @param scope 所属作用域，便于页面在跨层级汇总时定位
 * @author Joker.X
 */
data class RuleEditorIssue(
    val level: RuleEditorIssueLevel,
    @StringRes val messageResId: Int,
    val formatArgs: List<Any> = emptyList(),
    val target: RuleEditorIssueTarget = RuleEditorIssueTarget(),
    val range: SourceRange? = null,
    val ruleIndex: Int? = null,
    val scope: RuleGroupScope? = null,
) {
    /** 是否阻断保存。 */
    val isBlocking: Boolean
        get() = level.isBlocking
}

/**
 * 校验结果。
 *
 * @param issues 全部问题，按等级与出现顺序排列
 * @author Joker.X
 */
data class RuleEditorValidation(
    val issues: List<RuleEditorIssue> = emptyList(),
) {
    /** 是否存在阻断保存的问题。 */
    val hasBlockingIssue: Boolean
        get() = issues.any { it.isBlocking }

    /** 是否存在提示类问题。 */
    val hasWarning: Boolean
        get() = issues.any { !it.isBlocking }

    /** 是否完全通过校验。 */
    val isValid: Boolean
        get() = issues.isEmpty()

    /**
     * 查询指定字段的首个问题。
     *
     * @param field 字段标识
     * @param selectorIndex 选择器下标，为空表示不区分下标
     * @return 首个匹配的问题，没有时返回 null
     * @author Joker.X
     */
    fun firstFor(field: RuleEditorFieldKey, selectorIndex: Int? = null): RuleEditorIssue? =
        issues.firstOrNull { issue ->
            issue.target.field == field &&
                (selectorIndex == null || issue.target.selectorIndex == selectorIndex)
        }

    /**
     * 查询指定字段的首个阻断问题。
     *
     * @param field 字段标识
     * @return 首个阻断问题，没有时返回 null
     * @author Joker.X
     */
    fun firstBlockingFor(field: RuleEditorFieldKey): RuleEditorIssue? =
        issues.firstOrNull { it.isBlocking && it.target.field == field }
}
