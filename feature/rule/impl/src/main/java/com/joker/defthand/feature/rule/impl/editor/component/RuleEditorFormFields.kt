package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import androidx.compose.foundation.layout.padding
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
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
 * 版本匹配器弹层的表单状态。
 *
 * 弹层由 `AppBottomSheetState` 在 Scaffold 域统一渲染，标题栏动作与内容不在同一组合位置，
 * 因此草稿放在共享状态里：内容写入、标题栏动作读取。
 *
 * @author Joker.X
 */
class RuleEditorMatcherSheetForm {
    /** 最小版本号。 */
    var minimum by mutableStateOf("")

    /** 最大版本号。 */
    var maximum by mutableStateOf("")

    /** 版本名匹配模式。 */
    var pattern by mutableStateOf("")

    /** 包含取值，按行填写。 */
    var include by mutableStateOf("")

    /** 排除取值，按行填写。 */
    var exclude by mutableStateOf("")
}

/**
 * 版本匹配器编辑弹层。
 *
 * 匹配器字段较多且不常用，用底部弹层承载；包含与排除列表在弹层内按「一行一个取值」维护，
 * 便于直接粘贴一批取值。弹层交给项目统一的浮层宿主渲染。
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
        val form = RuleEditorMatcherSheetForm().apply {
            minimum = target.minimum
            maximum = target.maximum
            pattern = target.pattern
            include = target.include.joinToString("\n")
            exclude = target.exclude.joinToString("\n")
        }
        AppBottomSheetState.showContent(
            // 标题只写字段名：清除动作是图标，不会再和标题挤在同一行
            title = AppBottomSheetState.resolveString(
                if (target.kind == RuleEditorMatcherKind.VersionName) {
                    RuleRes.string.rule_editor_matcher_version_name
                } else {
                    RuleRes.string.rule_editor_matcher_version_code
                },
            ),
            options = AppSheetOptions(
                outsideMargin = RuleEditorSheetMargins,
                insideMargin = RuleEditorSheetMargins,
                // 标题栏左右与「添加云端模型」弹层一致：左侧关闭、右侧确认，均带页面同等边距
                startAction = {
                    AppIconButton(
                        onClick = { AppBottomSheetState.hide() },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = AppBottomSheetState.resolveString(CoreRes.string.rule_editor_cancel),
                        )
                    }
                },
                endAction = {
                    AppIconButton(
                        onClick = {
                            onConfirm(
                                RuleEditorMatcherTarget(
                                    kind = target.kind,
                                    minimum = form.minimum.trim(),
                                    maximum = form.maximum.trim(),
                                    pattern = form.pattern.trim(),
                                    include = form.include.toValueLines(),
                                    exclude = form.exclude.toValueLines(),
                                ),
                            )
                            AppBottomSheetState.hide()
                        },
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_check),
                            contentDescription = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_confirm),
                        )
                    }
                },
            ),
            content = { RuleEditorMatcherSheetContent(form = form, kind = target.kind, onClear = onClear) },
        )
    }
}

/**
 * 版本匹配器弹层内容。
 *
 * @param form 表单状态
 * @param kind 匹配器类型
 * @author Joker.X
 */
@Composable
private fun RuleEditorMatcherSheetContent(
    form: RuleEditorMatcherSheetForm,
    kind: RuleEditorMatcherKind,
    onClear: () -> Unit,
) {
    RuleEditorSheetContent {
        if (kind == RuleEditorMatcherKind.VersionName) {
            item {
                AppInputView(
                    value = form.pattern,
                    onValueChange = { value -> form.pattern = value },
                    modifier = Modifier.fillMaxWidth(),
                    title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_matcher_pattern),
                    showClearButton = true,
                )
            }
            item {
                // 正则对普通用户不直观，直接说明「整串匹配」和通配写法
                AppText(
                    text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_matcher_pattern_hint),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceContainerVariant,
                )
            }
        } else {
            item {
                AppInputView(
                    value = form.minimum,
                    onValueChange = { value -> form.minimum = value },
                    modifier = Modifier.fillMaxWidth(),
                    title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_matcher_minimum),
                    showClearButton = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            item {
                AppInputView(
                    value = form.maximum,
                    onValueChange = { value -> form.maximum = value },
                    modifier = Modifier.fillMaxWidth(),
                    title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_matcher_maximum),
                    showClearButton = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        }
        item {
            // 包含与排除按「一行一个取值」维护，便于直接粘贴一批值
            AppInputView(
                value = form.include,
                onValueChange = { value -> form.include = value },
                modifier = Modifier.fillMaxWidth(),
                title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_matcher_include),
                singleLine = false,
            )
        }
        item {
            AppInputView(
                value = form.exclude,
                onValueChange = { value -> form.exclude = value },
                modifier = Modifier.fillMaxWidth(),
                title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_matcher_exclude),
                singleLine = false,
            )
        }
        item {
            AppText(
                text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_matcher_lines_hint),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceContainerVariant,
            )
        }
        item {
            // 清除是破坏性动作，放在内容里而不是标题栏，避免与关闭按钮混淆
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppArrowPreference(
                    title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_matcher_clear),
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
