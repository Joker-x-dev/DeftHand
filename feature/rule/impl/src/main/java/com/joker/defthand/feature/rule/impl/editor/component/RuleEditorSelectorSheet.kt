package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import androidx.compose.foundation.layout.PaddingValues
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.HorizontalScroll
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall as SpaceHorizontalSmallValue
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.feature.rule.api.selector.SelectorDiagnostics
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.feature.rule.api.selector.SourceRange
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorMatchRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorMatchUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorSnapshotOption
import kotlinx.coroutines.delay
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 常用语法片段。
 *
 * 片段本身就是选择器语法，标签与插入内容一致：用户看到的即是要插入的内容，不需要再对照说明。
 */
private val SELECTOR_SNIPPETS = listOf(
    "@",
    " > ",
    " < ",
    " +n ",
    " - ",
    " <<n ",
    "||",
    "&&",
    "!",
    "[visibleToUser=true]",
    "[clickable=true]",
    "[childCount=0]",
)

/** 常规场景的成熟选择器模板，模板整段替换当前内容。 */
private val SELECTOR_TEMPLATE_RES_IDS = listOf(
    RuleRes.string.rule_editor_selector_template_splash to
        "[text*=\"跳过\" || text*=\"跳過\" || text*=\"skip\" || text*=\"Skip\"][text.length<10][width<300][visibleToUser=true]",
    RuleRes.string.rule_editor_selector_template_tencent to
        "@ImageView[childCount=0][text=null][desc=null][id=null][visibleToUser=true][width<90 && height<90] " +
        "< FrameLayout[childCount=1][text=null][desc=null][id=null][parent.childCount>3] +n FrameLayout >(1,2) " +
        "[text^=\"立即\" || text=\"查看详情\" || text=\"了解更多\" || text=\"去微信看看\" || text$=\"应用\"]",
    RuleRes.string.rule_editor_selector_template_pangle to
        "ImageView[childCount=0][text=null] < @ViewGroup[childCount=1][clickable=true][visibleToUser=true] " +
        "< ViewGroup +n ViewGroup[childCount=2] > [text=\"广告\"]",
    RuleRes.string.rule_editor_selector_template_permission to
        "[(text^=\"暂不\" || text=\"取消\" || text=\"关闭\" || text=\"不允许\" || text=\"不开启\") && text.length<6][visibleToUser=true]",
    RuleRes.string.rule_editor_selector_template_vid to
        "[vid=\"iv_close\"][clickable=true][visibleToUser=true]",
)

/** 校验去抖时长：输入过程中不必每个字符都跑一次解析。 */
private const val DIAGNOSTIC_DEBOUNCE_MILLIS = 250L

/** 试匹配结果里最多展示的节点行数。 */
private const val MATCH_ROW_LIMIT = 40

/**
 * 选择器弹层的表单状态。
 *
 * 弹层由 `AppBottomSheetState` 在 Scaffold 域统一渲染，标题栏动作与内容不在同一组合位置，
 * 因此草稿放在共享状态里：内容写入、标题栏动作读取。
 *
 * @param initialText 进入编辑时的选择器文本
 * @author Joker.X
 */
class RuleEditorSelectorSheetForm(initialText: String) {
    /** 当前选择器文本。 */
    var text by mutableStateOf(initialText)

    /** 是否尝试过确认，用于立即显示未通过校验的错误。 */
    var submitted by mutableStateOf(false)
}

/**
 * 选择器编辑弹层。
 *
 * 选择器是表达式语言，无法用枚举控件表达，因此采用「等宽多行输入 + 常用片段 + 场景模板 + 实时校验」四件套；
 * 校验直接复用引擎的解析与类型检查，与订阅加载阶段判定完全同源，并把出错区间高亮出来。
 *
 * 试匹配状态以 `StateFlow` 传入并在内容里收集：弹层内容由全局宿主持有，只有可观察状态才能跟着更新。
 * 试匹配状态由调用方逐项收集后以值传入，弹层内容随状态重组更新。
 *
 * @author Joker.X
 */
object RuleEditorSelectorSheet {

    /**
     * 展示选择器编辑弹层。
     *
     * @param title 弹层标题，取选择器字段名
     * @param initialText 进入编辑时的选择器文本
     * @param match 试匹配状态
     * @param enabled 是否允许编辑，保存期间为 false
     * @param actionRunning 是否存在运行中的辅助任务
     * @param testing 是否正在试匹配
     * @param capturing 是否正在采集快照
     * @param onTest 试匹配回调，参数为当前选择器文本
     * @param onSelectSnapshot 切换试匹配快照回调
     * @param onCaptureSnapshot 采集快照回调
     * @param onCancelAction 取消当前辅助任务回调
     * @param onConfirm 确认回调，参数为编辑后的选择器文本
     * @param onDismiss 关闭回调
     * @author Joker.X
     */
    fun show(
        title: String,
        initialText: String,
        match: RuleEditorMatchUiState,
        enabled: Boolean = true,
        actionRunning: Boolean = false,
        testing: Boolean = false,
        capturing: Boolean = false,
        onTest: (String) -> Unit,
        onSelectSnapshot: (Long) -> Unit,
        onCaptureSnapshot: () -> Unit,
        onCancelAction: () -> Unit = {},
        authoring: RuleEditorAuthoringUiState,
        onAuthorForNode: (Int, String) -> Unit,
        onConfirm: (String) -> Unit,
        onDismiss: () -> Unit = {},
    ) {
        val form = RuleEditorSelectorSheetForm(initialText)
        // 辅助任务运行期间锁定标题栏动作，避免关闭弹层时任务仍在回填
        val actionsEnabled = enabled && !actionRunning
        AppBottomSheetState.showContent(
            title = title,
            onDismissRequest = {
                AppBottomSheetState.hide()
                onDismiss()
            },
            options = AppSheetOptions(
                outsideMargin = RuleEditorSheetMargins,
                insideMargin = RuleEditorSheetMargins,
                // 标题栏左右与「添加云端模型」弹层一致：左侧关闭、右侧确认，均带页面同等边距
                startAction = {
                    AppIconButton(
                        onClick = {
                            AppBottomSheetState.hide()
                            onDismiss()
                        },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                        enabled = actionsEnabled,
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = stringResource(CoreRes.string.rule_editor_cancel),
                        )
                    }
                },
                endAction = {
                    AppIconButton(
                        onClick = {
                            // 非法选择器不关闭弹层，立即展示解析错误并保留用户输入
                            if (SelectorDiagnostics.diagnose(form.text) != null) {
                                form.submitted = true
                                return@AppIconButton
                            }
                            onConfirm(form.text)
                            AppBottomSheetState.hide()
                            onDismiss()
                        },
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                        enabled = actionsEnabled,
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_check),
                            contentDescription = stringResource(RuleRes.string.rule_editor_confirm),
                        )
                    }
                },
            ),
            content = {
                RuleEditorSelectorSheetContent(
                    form = form,
                    match = match,
                    enabled = enabled,
                    testing = testing,
                    capturing = capturing,
                    onTest = onTest,
                    onSelectSnapshot = onSelectSnapshot,
                    onCaptureSnapshot = onCaptureSnapshot,
                    onCancelAction = onCancelAction,
                    authoring = authoring,
                    onAuthorForNode = onAuthorForNode,
                )
            },
        )
    }
}

/**
 * 选择器编辑弹层内容。
 *
 * @param form 表单状态
 * @param match 试匹配状态
 * @param enabled 是否允许编辑，保存期间为 false
 * @param testing 是否正在试匹配
 * @param capturing 是否正在采集快照
 * @param onTest 试匹配回调
 * @param onSelectSnapshot 切换快照回调
 * @param onCaptureSnapshot 采集快照回调
 * @param onCancelAction 取消当前辅助任务回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorSelectorSheetContent(
    form: RuleEditorSelectorSheetForm,
    match: RuleEditorMatchUiState,
    enabled: Boolean = true,
    testing: Boolean = false,
    capturing: Boolean = false,
    onTest: (String) -> Unit,
    onSelectSnapshot: (Long) -> Unit,
    onCaptureSnapshot: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    authoring: RuleEditorAuthoringUiState = RuleEditorAuthoringUiState(),
    onAuthorForNode: (Int, String) -> Unit = { _, _ -> },
) {
    // 辅助任务运行或保存期间锁定内容输入与行内操作
    val actionRunning = testing || capturing
    val editable = enabled && !actionRunning
    // 去抖后的文本用于解析：长选择器逐字符解析会带来明显卡顿
    var debouncedText by remember(form) { mutableStateOf(form.text) }
    LaunchedEffect(form.text) {
        delay(DIAGNOSTIC_DEBOUNCE_MILLIS)
        debouncedText = form.text
    }
    // 提交失败后改为实时校验，避免用户修改后仍停留在旧错误上
    val diagnostic = remember(debouncedText, form.text, form.submitted) {
        SelectorDiagnostics.diagnose(if (form.submitted) form.text else debouncedText)
    }
    // 主题色只能在组合上下文读取，先取出再交给 remember 的计算体
    val errorContainer = AppColors.errorContainer
    val errorColor = AppColors.error
    val highlight = remember(diagnostic?.range, errorContainer, errorColor) {
        SelectorErrorHighlight(
            range = diagnostic?.range,
            containerColor = errorContainer,
            contentColor = errorColor,
        )
    }

    RuleEditorSheetContent {
        item {
            AppInputView(
                value = form.text,
                onValueChange = { value -> form.text = value },
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(RuleRes.string.rule_editor_selector_edit_hint),
                enabled = editable,
                textStyle = AppTextStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                visualTransformation = highlight,
                singleLine = false,
                // 编辑已有选择器时需要一键清空：清除入口由输入框自带按钮提供。
                showClearButton = true,
            )
        }
        if (debouncedText.isNotBlank()) {
            item {
                // 校验状态：合法给出正向反馈，非法给出引擎原始错误信息与出错位置
                if (diagnostic == null) {
                    AppTag(
                        text = stringResource(RuleRes.string.rule_editor_selector_valid),
                        tone = AppTagTone.SUCCESS,
                    )
                } else {
                    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                        AppTag(
                            text = stringResource(RuleRes.string.rule_editor_rule_selector_invalid),
                            tone = AppTagTone.DANGER,
                        )
                        AppText(
                            text = diagnostic.message,
                            style = AppTextStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                            color = AppColors.error,
                        )
                    }
                }
            }
        }
        item {
            // 片段追加到末尾：与用户在末尾继续书写的习惯一致，也不会打乱已有内容
            HorizontalScroll(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue)) {
                SELECTOR_SNIPPETS.forEach { snippet ->
                    AppTextButton(
                        text = snippet,
                        onClick = { form.text += snippet },
                        tone = AppTextButtonTone.FILLED,
                        enabled = editable,
                    )
                }
            }
        }
        item {
            val templateLabels = SELECTOR_TEMPLATE_RES_IDS.map { (labelResId, _) ->
                stringResource(labelResId)
            }
            // 试匹配、快照、模板与格式化统一为弹层灰底设置行卡片，行间分隔线由 COUI 列表分组绘制。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "selector-test") {
                        if (actionRunning) {
                            AppStatusSwitchingPreference(
                                title = stringResource(RuleRes.string.rule_editor_match_test),
                                status = stringResource(
                                    if (capturing) {
                                        RuleRes.string.rule_editor_action_capturing
                                    } else {
                                        RuleRes.string.rule_editor_action_testing
                                    },
                                ),
                                switching = true,
                            )
                        } else {
                            AppArrowPreference(
                                title = stringResource(RuleRes.string.rule_editor_match_test),
                                summary = matchSummaryText(match),
                                enabled = enabled,
                                // 没有快照时这一行直接变成"点此采集"：不额外加行，避免弹层高度变化把输入框位置顶偏
                                onClick = {
                                    if (match.snapshots.isEmpty()) onCaptureSnapshot() else onTest(form.text)
                                },
                            )
                        }
                    }
                    if (actionRunning) {
                        item(key = "selector-action-cancel") {
                            AppBasicComponent(
                                title = stringResource(CoreRes.string.rule_editor_cancel),
                                enabled = true,
                                onClick = onCancelAction,
                            )
                        }
                    }
                    if (match.snapshots.isNotEmpty()) {
                        item(key = "selector-snapshot") {
                            // 快照按采集时间倒序，默认选中最近一次
                            AppDropdownPreference(
                                items = match.snapshots.map { option -> option.label },
                                selectedIndex = match.selectedIndex,
                                title = stringResource(RuleRes.string.rule_editor_match_snapshot),
                                enabled = editable,
                                onSelectedIndexChange = { index ->
                                    match.snapshots.getOrNull(index)?.let { option -> onSelectSnapshot(option.id) }
                                },
                            )
                        }
                    }
                    item(key = "selector-template") {
                        AppDropdownPreference(
                            items = templateLabels,
                            // 模板是一次性动作：行尾不展示取值，列表里也不保留勾选。
                            selectedIndex = -1,
                            title = stringResource(RuleRes.string.rule_editor_selector_templates),
                            showValue = false,
                            enabled = editable,
                            onSelectedIndexChange = { index ->
                                SELECTOR_TEMPLATE_RES_IDS.getOrNull(index)?.let { (_, value) -> form.text = value }
                            },
                        )
                    }
                    item(key = "selector-format") {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_editor_selector_format),
                            enabled = editable,
                            // 引擎的打印器会统一空格、括号与关系偏移写法；文本非法时保持原样
                            summary = SelectorDiagnostics.format(debouncedText)?.takeIf { it != debouncedText },
                            onClick = {
                                SelectorDiagnostics.format(form.text)?.let { formatted -> form.text = formatted }
                            },
                        )
                    }
                }
            }
        }
        if (match.fragments.isNotEmpty()) {
            item {
                AppColumn {
                    match.fragments.forEach { fragment ->
                        AppTag(
                            text = fragment,
                            containerColor = AppColors.successContainer,
                            contentColor = AppColors.onSuccessContainer,
                        )
                    }
                }
            }
        }
        if (match.rows.isNotEmpty()) {
            item {
                AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                    AppPreferenceCategory(title = stringResource(RuleRes.string.rule_editor_match_nodes))
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                        AppListGroup {
                            match.rows.take(MATCH_ROW_LIMIT).forEach { row ->
                                item(key = row.index) {
                                    RuleEditorMatchNodeRow(
                                        row = row,
                                        authoringRunning = authoring.running,
                                        onAuthor = { intent -> onAuthorForNode(row.index, intent) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (match.truncated) {
                item {
                    AppText(
                        text = stringResource(
                            RuleRes.string.rule_editor_match_truncated,
                            MATCH_ROW_LIMIT,
                        ),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
        }
    }
}

/**
 * 试匹配状态文案。
 *
 * 未采集快照、尚未试过、快照为旧格式、命中数量与未命中分别给不同说明，
 * 让「试匹配」这一行本身就能说明当前状态，不额外占用弹层空间。
 *
 * @param match 试匹配状态
 * @return 当前语言下的状态文案
 * @author Joker.X
 */
@Composable
private fun matchSummaryText(match: RuleEditorMatchUiState): String = when {
    match.snapshots.isEmpty() -> stringResource(RuleRes.string.rule_editor_match_no_snapshot)
    !match.hasResult -> stringResource(RuleRes.string.rule_editor_match_not_tested)
    match.oldFormatSnapshot -> stringResource(RuleRes.string.rule_editor_match_old_format)
    match.hasMatch -> stringResource(RuleRes.string.rule_editor_match_hit, match.matchedCount)
    else -> stringResource(RuleRes.string.rule_editor_match_miss)
}

/**
 * 试匹配节点行。
 *
 * 命中节点用成功色强调；未命中节点按层级缩进，缩进以设计令牌为步长并限制最大层级，
 * 避免深树把文本挤出屏幕。
 *
 * @param row 节点行
 * @author Joker.X
 */
@Composable
private fun RuleEditorMatchNodeRow(
    row: RuleEditorMatchRow,
    authoringRunning: Boolean,
    onAuthor: (String) -> Unit,
) {
    // 节点按层级缩进：缩进以设计令牌为步长并限制最大层级，避免深树把文本挤出屏幕
    val indent = SpacePaddingSmall * row.depth.coerceAtMost(MATCH_INDENT_MAX_DEPTH)
    AppBasicComponent(
        insideMargin = PaddingValues(
            start = SpacePaddingMedium + indent,
            end = SpacePaddingMedium,
            top = SpacePaddingSmall,
            bottom = SpacePaddingSmall,
        ),
    // 暂时屏蔽节点行的 AI 入口（生成链路待完善，定稿后取消注释即可恢复）
    //         // 节点行的 AI 入口同样由开关隐藏（见 RuleEditorAiEntry）：生成链路还在打磨
//         endActions = if (RuleEditorAiEntry.ENABLED) {
//             {
//                 // 点某个节点行的「AI」＝把该节点当作目标，让模型写选择器；
//                 // 生成结果会先用同一份快照验证是否命中它，再回到这里确认
//                 IconButton(
//                     onClick = {
//                         AppDialogState.input(
//                             title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_author),
//                             label = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_intent_hint),
//                             onConfirm = { intent -> onAuthor(intent) },
//                         )
//                     },
//                 ) {
//                     Text(
//                         text = if (authoringRunning) "…" else "AI",
//                         style = AppTextStyles.footnote2,
//                         color = AppColors.primary,
//                     )
//                 }
//             }
//         } else {
//             null
//         },
    ) {
        AppText(
            text = row.text,
            style = AppTextStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
            color = if (row.matched) AppColors.primary else AppColors.onSurfaceContainerVariant,
        )
    }
}

/** 试匹配节点树的最大缩进层级。 */
private const val MATCH_INDENT_MAX_DEPTH = 8

/**
 * 选择器错误区间高亮。
 *
 * 只做样式叠加、不改变文本长度，因此可以安全使用恒等偏移映射；颜色从组合上下文传入，
 * 避免在非组合代码里读取主题。
 *
 * @param range 出错区间，为空时不叠加任何样式
 * @param containerColor 出错区间背景色
 * @param contentColor 出错区间前景色
 * @author Joker.X
 */
private class SelectorErrorHighlight(
    private val range: SourceRange?,
    private val containerColor: Color,
    private val contentColor: Color,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val target = range ?: return TransformedText(text, OffsetMapping.Identity)
        val start = target.start.coerceIn(0, text.length)
        val end = target.end.coerceIn(start, text.length)
        if (start == end) return TransformedText(text, OffsetMapping.Identity)
        val transformed = buildAnnotatedString {
            append(text)
            addStyle(
                style = SpanStyle(
                    background = containerColor,
                    color = contentColor,
                    textDecoration = TextDecoration.Underline,
                ),
                start = start,
                end = end,
            )
        }
        return TransformedText(transformed, OffsetMapping.Identity)
    }
}

/**
 * 选择器编辑弹层浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorSelectorSheetPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            RuleEditorSelectorSheetContent(
                form = RuleEditorSelectorSheetForm(
                    initialText = "@[vid=\"iv_close\"] - [vid=\"rl_ad\"][visibleToUser=true]",
                ),
                match = RuleEditorMatchUiState(
                    snapshots = listOf(
                        RuleEditorSnapshotOption(id = 1L, label = "哔哩哔哩 · 10:24"),
                        RuleEditorSnapshotOption(id = 2L, label = "哔哩哔哩 · 09:58"),
                    ),
                    selectedSnapshotId = 1L,
                ),
                onTest = {},
                onSelectSnapshot = {},
            )
        }
    }
}
