package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.form.AppFormBottomSheet
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.itemAfterInput
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppInputPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.model.EditorTextField
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupSwitchField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.RuleInheritSwitchField
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 文本与数值字段分组内容。
 *
 * 每个字段是一张自带底色的卡片式输入框，直接落在页面或弹层背景上，不再套外层卡片；
 * 字段名显示在输入框标题行，说明放在输入框下方。
 *
 * @param fields 要展示的字段
 * @param valueOf 读取字段当前文本
 * @param onValueChange 字段变更回调
 * @param supportingTextOf 字段下方的补充说明，返回非空时替换字段自带说明
 * @author Joker.X
 */
@Composable
fun RuleEditorTextFieldGroup(
    fields: List<EditorTextField>,
    valueOf: (EditorTextField) -> String,
    onValueChange: (EditorTextField, String) -> Unit,
    supportingTextOf: @Composable (EditorTextField) -> String? = { null },
) {
    if (fields.isEmpty()) return
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalLarge)) {
        fields.forEach { field ->
            // 字段与它自己的说明贴紧，字段之间才是大间距：否则说明文字会漂在两个输入框中间，看不出属于谁
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                val unit = field.unitResId?.let { stringResource(it) }
                val label = unit?.let { "${stringResource(field.labelResId)} · $it" }
                    ?: stringResource(field.labelResId)
                AppInputView(
                    value = valueOf(field),
                    onValueChange = { value -> onValueChange(field, value) },
                    modifier = Modifier.fillMaxWidth(),
                    title = label,
                    // 内联字段常带自动生成初值，只需改其中一部分：清除入口由输入框自带按钮提供。
                    showClearButton = true,
                    keyboardOptions = if (field.numeric) {
                        KeyboardOptions(keyboardType = KeyboardType.Number)
                    } else {
                        KeyboardOptions.Default
                    },
                )
                val supporting = supportingTextOf(field)
                    ?: field.hintResId?.let { hintResId -> stringResource(hintResId) }
                if (supporting != null) {
                    AppText(
                        text = supporting,
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
        }
    }
}

/** 三态字段「跟随规则组」在下拉中的下标。 */
private const val TRI_STATE_FOLLOW_INDEX = 0

/** 三态字段「是」在下拉中的下标。 */
private const val TRI_STATE_ON_INDEX = 1

/** 三态字段「否」在下拉中的下标。 */
private const val TRI_STATE_OFF_INDEX = 2

/**
 * 可继承三态字段分组内容。
 *
 * 不带头部卡片：可作为可展开区块的内容使用；行间分隔线由 COUI 列表分组绘制。
 * 三态用下拉表达（跟随 / 是 / 否），跟随项直接带上规则组的当前取值，避免用户为了确认而反复展开折叠。
 *
 * @param fields 要展示的字段
 * @param valueOf 读取字段当前取值
 * @param onValueChange 字段变更回调
 * @param effectiveTextOf 规则组当前取值的展示文案
 * @author Joker.X
 */
@Composable
fun RuleEditorTriStateGroup(
    fields: List<RuleInheritSwitchField>,
    valueOf: (RuleInheritSwitchField) -> Boolean?,
    onValueChange: (RuleInheritSwitchField, Boolean?) -> Unit,
    effectiveTextOf: @Composable (RuleInheritSwitchField) -> String,
) {
    if (fields.isEmpty()) return
    // 行间分隔线由 COUI 列表分组按行位置绘制，调用方不再手工插线。
    AppListGroup {
        fields.forEach { field ->
            item(key = field) {
                val items = listOf(
                    // 选项只放选项本身；规则组当前取值放副标题，避免选项里塞一句描述
                    stringResource(RuleRes.string.rule_editor_rule_inherit_follow_short),
                    stringResource(RuleRes.string.rule_editor_rule_value_on),
                    stringResource(RuleRes.string.rule_editor_rule_value_off),
                )
                AppDropdownPreference(
                    items = items,
                    selectedIndex = when (valueOf(field)) {
                        null -> TRI_STATE_FOLLOW_INDEX
                        true -> TRI_STATE_ON_INDEX
                        false -> TRI_STATE_OFF_INDEX
                    },
                    title = stringResource(field.labelResId),
                    summary = stringResource(
                        RuleRes.string.rule_editor_rule_group_current,
                        effectiveTextOf(field),
                    ),
                    // 跟随、开启与关闭各自用链接、勾选与关闭图标。
                    itemIcons = listOf(
                        CoreRes.drawable.ic_tabler_link,
                        CoreRes.drawable.ic_tabler_check,
                        CoreRes.drawable.ic_tabler_x,
                    ),
                    onSelectedIndexChange = { index ->
                        onValueChange(
                            field,
                            when (index) {
                                TRI_STATE_ON_INDEX -> true
                                TRI_STATE_OFF_INDEX -> false
                                else -> null
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun RuleEditorSwitchCard(
    fields: List<GroupSwitchField>,
    draft: GroupDraft,
    onSwitchChange: (GroupSwitchField, Boolean) -> Unit,
) {
    if (fields.isEmpty()) return
    AppCard(modifier = Modifier.fillMaxWidth()) {
        RuleEditorSwitchGroup(
            fields = fields,
            draft = draft,
            onSwitchChange = onSwitchChange,
        )
    }
}

/**
 * 开关字段分组内容。
 *
 * 不带头部卡片：可作为可展开区块的内容使用。
 *
 * @param fields 要展示的字段
 * @param draft 规则组草稿
 * @param onSwitchChange 开关变更回调
 * @author Joker.X
 */
@Composable
fun RuleEditorSwitchGroup(
    fields: List<GroupSwitchField>,
    draft: GroupDraft,
    onSwitchChange: (GroupSwitchField, Boolean) -> Unit,
) {
    if (fields.isEmpty()) return
    // 不带头部卡片：可作为可展开区块的内容使用；行间分隔线由 COUI 列表分组绘制。
    AppListGroup {
        fields.forEach { field ->
            item(key = field) {
                AppSwitchPreference(
                    title = stringResource(field.labelResId),
                    summary = field.hintResId?.let { stringResource(it) },
                    checked = field.valueOf(draft),
                    onCheckedChange = { value -> onSwitchChange(field, value) },
                )
            }
        }
    }
}

/**
 * 版本匹配器弹层的不可变草稿。
 *
 * 包含与排除列表以多行文本保存，确认时才拆分为取值列表。
 *
 * @param minimum 最小版本号
 * @param maximum 最大版本号
 * @param pattern 版本名正则
 * @param include 包含取值，按行填写
 * @param exclude 排除取值，按行填写
 * @author Joker.X
 */
internal data class RuleEditorMatcherDraft(
    val minimum: String,
    val maximum: String,
    val pattern: String,
    val include: String,
    val exclude: String,
)

/**
 * 版本匹配器弹层字段错误。
 *
 * @author Joker.X
 */
internal enum class RuleEditorMatcherError {
    /** 版本名正则无法解析。 */
    PATTERN_INVALID,

    /** 最小版本号不是整数。 */
    MINIMUM_INVALID,

    /** 最大版本号不是整数。 */
    MAXIMUM_INVALID,

    /** 最小版本号大于最大版本号。 */
    RANGE_INVALID,

    /** 包含列表存在非整数取值。 */
    INCLUDE_INVALID,

    /** 排除列表存在非整数取值。 */
    EXCLUDE_INVALID,
}

/**
 * 版本匹配器编辑弹层。
 *
 * 匹配器字段较多且不常用，用底部弹层承载；包含与排除列表在弹层内按「一行一个取值」维护，
 * 便于直接粘贴一批取值。确认前校验版本号范围与正则格式，错误显示在对应输入框下方。
 *
 * @author Joker.X
 */
object RuleEditorMatcherSheet {

    /**
     * 展示版本匹配器弹层。
     *
     * @param target 编辑对象
     * @param onConfirm 确认回调，参数为编辑后的匹配器
     * @param onClear 清除匹配器回调
     * @author Joker.X
     */
    fun show(
        target: RuleEditorMatcherTarget,
        onConfirm: (RuleEditorMatcherTarget) -> Unit,
        onClear: () -> Unit,
    ) {
        val initial = RuleEditorMatcherDraft(
            minimum = target.minimum,
            maximum = target.maximum,
            pattern = target.pattern,
            include = target.include.joinToString("\n"),
            exclude = target.exclude.joinToString("\n"),
        )
        val canClear = listOf(
            initial.minimum,
            initial.maximum,
            initial.pattern,
            initial.include,
            initial.exclude,
        ).any { it.isNotBlank() }
        showAppFormBottomSheet(
            title = AppBottomSheetState.resolveString(
                if (target.kind == RuleEditorMatcherKind.VersionName) {
                    RuleRes.string.rule_editor_matcher_version_name
                } else {
                    RuleRes.string.rule_editor_matcher_version_code
                },
            ),
            initial = initial,
            validator = { draft -> validateMatcher(draft, target.kind) },
            errorIndex = { error -> matcherErrorItemIndex(error) },
            onConfirm = { draft ->
                onConfirm(
                    RuleEditorMatcherTarget(
                        kind = target.kind,
                        minimum = draft.minimum.trim(),
                        maximum = draft.maximum.trim(),
                        pattern = draft.pattern.trim(),
                        include = draft.include.toValueLines(),
                        exclude = draft.exclude.toValueLines(),
                    ),
                )
            },
        ) { draft, errors, edit ->
            matcherInputs(
                draft = draft,
                errors = errors,
                kind = target.kind,
                canClear = canClear,
                onClear = onClear,
                edit = edit,
            )
        }
    }
}

/**
 * 校验版本匹配器草稿。
 *
 * @param draft 表单草稿
 * @param kind 匹配器种类
 * @return 字段错误集合，顺序即首错顺序
 * @author Joker.X
 */
internal fun validateMatcher(
    draft: RuleEditorMatcherDraft,
    kind: RuleEditorMatcherKind,
): Map<RuleEditorMatcherError, Unit> = buildMap {
    if (kind == RuleEditorMatcherKind.VersionName) {
        val pattern = draft.pattern.trim()
        if (pattern.isNotEmpty() && runCatching { Regex(pattern) }.isFailure) {
            put(RuleEditorMatcherError.PATTERN_INVALID, Unit)
        }
    } else {
        val minimum = draft.minimum.trim()
        val maximum = draft.maximum.trim()
        val minimumValue = minimum.toIntOrNull()
        val maximumValue = maximum.toIntOrNull()
        if (minimum.isNotEmpty() && minimumValue == null) {
            put(RuleEditorMatcherError.MINIMUM_INVALID, Unit)
        }
        if (maximum.isNotEmpty() && maximumValue == null) {
            put(RuleEditorMatcherError.MAXIMUM_INVALID, Unit)
        }
        if (minimumValue != null && maximumValue != null && minimumValue > maximumValue) {
            put(RuleEditorMatcherError.RANGE_INVALID, Unit)
        }
        // 整数匹配器的包含与排除取值必须是整数，粘贴内容逐行校验
        if (draft.include.toValueLines().any { it.toIntOrNull() == null }) {
            put(RuleEditorMatcherError.INCLUDE_INVALID, Unit)
        }
        if (draft.exclude.toValueLines().any { it.toIntOrNull() == null }) {
            put(RuleEditorMatcherError.EXCLUDE_INVALID, Unit)
        }
    }
}

/**
 * 把字段错误映射到弹层条目下标，用于校验失败时滚动到首个错误字段。
 *
 * @param error 字段错误
 * @return 条目下标
 * @author Joker.X
 */
internal fun matcherErrorItemIndex(error: RuleEditorMatcherError): Int = when (error) {
    RuleEditorMatcherError.PATTERN_INVALID,
    RuleEditorMatcherError.MINIMUM_INVALID,
    RuleEditorMatcherError.MAXIMUM_INVALID,
    RuleEditorMatcherError.RANGE_INVALID,
    -> 0

    RuleEditorMatcherError.INCLUDE_INVALID -> 1
    RuleEditorMatcherError.EXCLUDE_INVALID -> 2
}

/**
 * 版本匹配器弹层输入项，错误直接显示在对应输入框下方。
 *
 * @param draft 表单草稿
 * @param errors 字段错误
 * @param kind 匹配器种类
 * @param canClear 已有版本限制，允许清除
 * @param onClear 清除匹配器回调
 * @param edit 修改草稿
 * @author Joker.X
 */
private fun LazyListScope.matcherInputs(
    draft: RuleEditorMatcherDraft,
    errors: Map<RuleEditorMatcherError, Unit>,
    kind: RuleEditorMatcherKind,
    canClear: Boolean,
    onClear: () -> Unit,
    edit: (RuleEditorMatcherDraft) -> Unit,
) {
    if (kind == RuleEditorMatcherKind.VersionName) {
        item(key = "matcher-pattern-group") {
            AppFormGroup {
                item(key = "matcher-pattern") {
                    AppInputPreference(
                        title = stringResource(RuleRes.string.rule_editor_matcher_pattern),
                        hint = stringResource(RuleRes.string.rule_editor_matcher_pattern_hint),
                        value = draft.pattern,
                        onValueChange = { value -> edit(draft.copy(pattern = value)) },
                        errorMessage = if (errors.containsKey(RuleEditorMatcherError.PATTERN_INVALID)) {
                            stringResource(RuleRes.string.rule_editor_matcher_pattern_invalid)
                        } else {
                            ""
                        },
                    )
                }
            }
        }
    } else {
        item(key = "matcher-range-group") {
            val minimumHasError = errors.containsKey(RuleEditorMatcherError.RANGE_INVALID) ||
                errors.containsKey(RuleEditorMatcherError.MINIMUM_INVALID)
            AppFormGroup {
                item(key = "matcher-minimum") {
                    AppInputPreference(
                        title = stringResource(RuleRes.string.rule_editor_matcher_minimum),
                        hint = stringResource(RuleRes.string.rule_editor_matcher_minimum_hint),
                        value = draft.minimum,
                        onValueChange = { value -> edit(draft.copy(minimum = value)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        errorMessage = when {
                            errors.containsKey(RuleEditorMatcherError.RANGE_INVALID) ->
                                stringResource(RuleRes.string.rule_editor_matcher_range_invalid)
                            errors.containsKey(RuleEditorMatcherError.MINIMUM_INVALID) ->
                                stringResource(RuleRes.string.rule_editor_matcher_minimum_invalid)
                            else -> ""
                        },
                    )
                }
                itemAfterInput(key = "matcher-maximum", previousHasError = minimumHasError) {
                    AppInputPreference(
                        title = stringResource(RuleRes.string.rule_editor_matcher_maximum),
                        hint = stringResource(RuleRes.string.rule_editor_matcher_maximum_hint),
                        value = draft.maximum,
                        onValueChange = { value -> edit(draft.copy(maximum = value)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        errorMessage = if (errors.containsKey(RuleEditorMatcherError.MAXIMUM_INVALID)) {
                            stringResource(RuleRes.string.rule_editor_matcher_maximum_invalid)
                        } else {
                            ""
                        },
                    )
                }
            }
        }
    }
    val linesHintRes = if (kind == RuleEditorMatcherKind.VersionName) {
        RuleRes.string.rule_editor_matcher_lines_hint_name
    } else {
        RuleRes.string.rule_editor_matcher_lines_hint_code
    }
    item(key = "matcher-include") {
        // 包含与排除按「一行一个取值」维护，放置在输入框占位里，便于直接粘贴一批值
        AppInputView(
            value = draft.include,
            onValueChange = { value -> edit(draft.copy(include = value)) },
            modifier = Modifier.fillMaxWidth(),
            title = stringResource(RuleRes.string.rule_editor_matcher_include),
            label = stringResource(linesHintRes),
            singleLine = false,
            errorMessage = if (errors.containsKey(RuleEditorMatcherError.INCLUDE_INVALID)) {
                stringResource(RuleRes.string.rule_editor_matcher_values_invalid)
            } else {
                ""
            },
        )
    }
    item(key = "matcher-exclude") {
        AppInputView(
            value = draft.exclude,
            onValueChange = { value -> edit(draft.copy(exclude = value)) },
            modifier = Modifier.fillMaxWidth(),
            title = stringResource(RuleRes.string.rule_editor_matcher_exclude),
            label = stringResource(linesHintRes),
            singleLine = false,
            errorMessage = if (errors.containsKey(RuleEditorMatcherError.EXCLUDE_INVALID)) {
                stringResource(RuleRes.string.rule_editor_matcher_values_invalid)
            } else {
                ""
            },
        )
    }
    if (canClear) {
        item(key = "matcher-clear") {
            // 清除是破坏性动作，放在内容里而不是标题栏，避免与关闭按钮混淆
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    title = stringResource(RuleRes.string.rule_editor_matcher_clear),
                    titleColor = AppColors.error,
                    onClick = {
                        onClear()
                        AppBottomSheetState.hide()
                    },
                )
            }
        }
    }
}


/**
 * 把多行文本拆成取值列表。
 *
 * @return 去空行与去首尾空白后的取值列表
 * @author Joker.X
 */
private fun String.toValueLines(): List<String> =
    lines().map { it.trim() }.filter { it.isNotEmpty() }

/**
 * 版本匹配器弹层浅色 + 深色预览，覆盖版本号范围错误态
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorMatcherSheetPreview() {
    AppTheme {
        AppFormBottomSheet {
            matcherInputs(
                draft = RuleEditorMatcherDraft(
                    minimum = "3000",
                    maximum = "2000",
                    pattern = "",
                    include = "3000\n3001",
                    exclude = "",
                ),
                errors = mapOf(RuleEditorMatcherError.RANGE_INVALID to Unit),
                kind = RuleEditorMatcherKind.VersionCode,
                canClear = true,
                onClear = {},
                edit = {},
            )
        }
    }
}

/**
 * 版本名匹配器弹层浅色 + 深色预览，覆盖正则提示与多行取值占位
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorMatcherVersionNamePreview() {
    AppTheme {
        AppFormBottomSheet {
            matcherInputs(
                draft = RuleEditorMatcherDraft(
                    minimum = "",
                    maximum = "",
                    pattern = "^1\\..*",
                    include = "1.0.0",
                    exclude = "",
                ),
                errors = emptyMap(),
                kind = RuleEditorMatcherKind.VersionName,
                canClear = true,
                onClear = {},
                edit = {},
            )
        }
    }
}

/**
 * 表单字段组件浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorFormFieldsPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            RuleEditorTextFieldGroup(
                fields = GroupTextField.basicOf(RuleGroupScope.Global),
                valueOf = { field -> (field as GroupTextField).valueOf(GroupDraft(scope = RuleGroupScope.Global)) },
                onValueChange = { _, _ -> },
            )
            RuleEditorSwitchCard(
                fields = GroupSwitchField.basicOf(RuleGroupScope.Global),
                draft = GroupDraft(scope = RuleGroupScope.Global),
                onSwitchChange = { _, _ -> },
            )
            AppCard(modifier = Modifier.fillMaxWidth()) {
                RuleEditorTriStateGroup(
                    fields = RuleInheritSwitchField.of(RuleGroupScope.App),
                    valueOf = { null },
                    onValueChange = { _, _ -> },
                    effectiveTextOf = { "true" },
                )
            }
            RuleEditorFieldListCard(
                fieldTitleResId = RuleRes.string.rule_editor_group_section_urls,
                itemCount = 1,
                onAdd = {},
            ) { index ->
                RuleEditorFieldRow(
                    title = "https://i.gkd.li/i/13049284",
                    index = index,
                    actions = {},
                )
            }
        }
    }
}
