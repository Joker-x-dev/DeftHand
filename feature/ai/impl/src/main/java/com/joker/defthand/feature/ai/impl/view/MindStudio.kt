package com.joker.defthand.feature.ai.impl.view

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as Icons
import com.joker.defthand.core.state.AppDialogListItem
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.dialog.AppListDialog
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import com.joker.defthand.core.ui.component.menu.AppMenuIcon
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppButtonPreference
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.ai.impl.R
import com.joker.defthand.feature.ai.impl.component.AiMemoryEditor
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeKind
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryScope
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.MindMarkdownStructuredCodec as Codec
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.MindMarkdownStructuredCodec.MindSectionEntry
import kotlinx.coroutines.launch

/**
 * 记忆工作区，按 Eta 的文档章节展示可独立操作的条目。
 * @param entries 已加载的文档
 * @param page 当前分栏
 * @param saving 写入期间禁止重复提交
 * @param onPage 选择分栏
 * @param onClear 清空当前文档
 * @param onSettings 打开感知与通知表单
 * @param pulse 最近整理结果
 * @param running 整理是否正在运行
 * @param onRefresh 触发手动整理
 * @param onRaw 打开完整文档编辑器
 * @param onSave 按原始文档版本提交修改
 */
@Composable
internal fun MindStudio(
    entries: List<AiMemoryScopeEntry>,
    page: Int,
    saving: Boolean,
    onPage: (Int) -> Unit,
    onRefresh: () -> Unit,
    pulse: String?,
    running: Boolean,
    onClear: (String) -> Unit,
    onSettings: () -> Unit,
    onRaw: (AiMemoryScopeEntry?) -> Unit,
    onSave: (AiMemoryScopeEntry, String) -> Unit,
) {
    var markdown by rememberSaveable { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var confirmPulse by remember { mutableStateOf(false) }
    // 编辑副本仅随页面存活，不把私人正文序列化进系统状态包。
    val drafts = remember { mutableStateMapOf<String, Pair<String, String>>() }
    val leaveEditor = {
        if (drafts.isEmpty()) markdown = false else confirmExit = true
    }
    BackHandler(enabled = markdown) { leaveEditor() }
    if (confirmExit) AppConfirmDialog(
        show = true, title = stringResource(R.string.studio_discard),
        onDismissRequest = { confirmExit = false }, onCancel = { confirmExit = false },
        onConfirm = { drafts.clear(); markdown = false; confirmExit = false },
    )
    if (confirmPulse) AppConfirmDialog(
        show = true, title = stringResource(R.string.studio_refresh),
        summary = stringResource(R.string.studio_consent),
        onDismissRequest = { confirmPulse = false }, onCancel = { confirmPulse = false },
        onConfirm = { confirmPulse = false; onRefresh() },
    )
    val pager = rememberPagerState(initialPage = page) { 3 }
    val coroutine = rememberCoroutineScope()
    LaunchedEffect(pager.settledPage) { onPage(pager.settledPage) }
    val scopes = listOf(AgentMemoryScope.Focus, AgentMemoryScope.Global, AgentMemoryScope.Rapport)
    val current = entries.firstOrNull { it.storageKey == scopes[pager.currentPage].storageKey }
    val tabs = listOf(R.string.studio_focus, R.string.studio_memory, R.string.studio_rapport).map { stringResource(it) }
    AppScaffold(
        title = R.string.ai_memory_title,
        contentShouldConsumePadding = true,
        onBackClick = { if (markdown) leaveEditor() else navigateBack() },
        topBarActions = {
            val rotation = if (running) {
                val transition = rememberInfiniteTransition(label = "mind")
                transition.animateFloat(
                    initialValue = 0f, targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing)),
                    label = "organize",
                ).value
            } else 0f
            AppIconButton(
                painterResource(R.drawable.ic_tabler_refresh), stringResource(R.string.studio_refresh),
                { confirmPulse = true }, enabled = !saving && !running && drafts.isEmpty(),
                iconModifier = Modifier.rotate(rotation),
            )
            if (current != null) {
                StudioMenu(current, onSettings, markdown, !saving && !pager.isScrollInProgress,
                    drafts.isEmpty(), { if (markdown) leaveEditor() else markdown = true }, onClear, onSave)
            }
        },
        topBarBottomContent = {
            AppSegmentButton(
                items = tabs,
                selectedIndex = pager.currentPage,
                onSelectedIndexChange = { index -> coroutine.launch { pager.animateScrollToPage(index) } },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
            )
        },
    ) { padding ->
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), userScrollEnabled = !saving) { index ->
            val doc = entries.firstOrNull { it.storageKey == scopes[index].storageKey }
            if (markdown && doc != null) {
                val draft = drafts[doc.storageKey]
                LaunchedEffect(doc.content, draft) {
                    if (draft?.second == doc.content) drafts.remove(doc.storageKey)
                }
                MiuixPageLazyColumn(contentPadding = padding) {
                    animatedPageItem(key = doc.storageKey) {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            AppColumn {
                                AppButtonPreference(
                                    title = listOf("FOCUS.md", "MEMORY.md", "RAPPORT.md")[index],
                                    summary = stringResource(R.string.studio_size, (draft?.second ?: doc.content).length),
                                    buttonText = stringResource(R.string.studio_read_short),
                                    onButtonClick = { if (!saving) leaveEditor() },
                                )
                                AiMemoryEditor(draft?.second ?: doc.content, !saving) { text ->
                                    if (text == doc.content) drafts.remove(doc.storageKey)
                                    else drafts[doc.storageKey] = (draft?.first ?: doc.content) to text
                                }
                                if (draft != null) {
                                    if (draft.first != doc.content) AppText(stringResource(R.string.ai_memory_conflict))
                                    AppTextButton(stringResource(R.string.ai_memory_save),
                                        { onSave(doc, draft.second) }, enabled = !saving && draft.first == doc.content)
                                }
                            }
                        }
                    }
                }
            } else StudioPage(index, padding, entries, doc, saving, onRaw, onSave, pulse)
        }
    }
}

/**
 * 各页独立维护滚动位置与编辑目标。
 * @param pulse 整理结果
 * @param page 文档序号
 * @param padding 页面安全间距
 * @param entries 全部记忆
 * @param doc 所属文档
 * @param saving 写入状态
 * @param onRaw 编辑原文
 * @param onSave 提交编辑
 */
@Composable
private fun StudioPage(
    page: Int,
    padding: PaddingValues,
    entries: List<AiMemoryScopeEntry>,
    doc: AiMemoryScopeEntry?,
    saving: Boolean,
    onRaw: (AiMemoryScopeEntry?) -> Unit,
    onSave: (AiMemoryScopeEntry, String) -> Unit,
    pulse: String?,
) {
    val groups = remember(doc, page) {
        val defaults = when (page) {
            0 -> Codec.FOCUS_CANONICAL_SECTIONS
            1 -> listOf(Codec.MEMORY_SECTION_CORE)
            else -> Codec.RAPPORT_CANONICAL_SECTIONS
        }
        val sections = Codec.parse(doc?.content.orEmpty()).sections
        val groups = defaults.associateWith { mutableListOf<MindSectionEntry>() }.toMutableMap()
        sections.filter { it.entries.isNotEmpty() }.forEach {
            groups.getOrPut(Codec.canonicalizeSectionTitle(it.title)) { mutableListOf() }.addAll(it.entries)
        }
        groups
    }
    val notes = if (page == 0) entries.filter { it.kind == AiMemoryScopeKind.BRIEF } else emptyList()
    val empty = notes.isEmpty() && groups.values.all { it.isEmpty() }
    MiuixPageLazyColumn(contentPadding = padding) {
        if (pulse != null && page == 0) animatedPageItem(key = "pulse") {
            AppCard(modifier = Modifier.fillMaxWidth()) { AppBasicComponent(summary = pulse) }
        }
        if (empty) {
            animatedPageItem(key = "empty-$page") {
                StudioEmpty(page, groups.keys.filter { it.isNotBlank() }, doc != null && !saving) { section, value ->
                    if (doc != null) onSave(doc, Codec.upsertSectionItem(doc.content, section, value).content)
                }
            }
            return@MiuixPageLazyColumn
        }
        groups.forEach { (section, rows) ->
            animatedPageItem(key = "$page:$section") {
                AppColumn {
                    MindSection(section, rows, doc != null && !saving) { body ->
                        if (doc != null) onSave(doc, body(doc.content))
                    }
                }
            }
        }
        if (notes.isNotEmpty()) animatedPageItem(key = "briefs") {
            AppColumn {
                AppPreferenceCategory(stringResource(R.string.studio_notes))
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppListGroup {
                        notes.forEach { note ->
                            item(key = note.storageKey) {
                                AppArrowPreference(
                                    title = note.content.lineSequence().first().removePrefix("# ").ifBlank { note.label },
                                    onClick = { onRaw(note) },
                                    enabled = !saving,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 统一整页空态。单一分组直接录入，多分组先选择归属。
 * @param page 当前文档序号
 * @param sections 允许添加记录的章节
 * @param enabled 是否允许写入
 * @param add 按章节提交新条目
 */
@Composable
private fun StudioEmpty(page: Int, sections: List<String>, enabled: Boolean, add: (String, String) -> Unit) {
    var choosing by remember(page) { mutableStateOf(false) }
    var target by remember(page) { mutableStateOf<String?>(null) }
    val action = stringResource(R.string.studio_add_record)
    AppCard(modifier = Modifier.fillMaxWidth()) {
        EmptyData(
            modifier = Modifier.height(EmptyCardHeight),
            message = when (page) {
                0 -> R.string.studio_empty_focus
                1 -> R.string.ai_memory_empty_title
                else -> R.string.studio_empty_rapport
            },
            subtitle = when (page) {
                0 -> R.string.studio_hint
                1 -> R.string.studio_memory_hint
                else -> R.string.studio_rapport_hint
            },
            retryButtonText = R.string.studio_add_record,
            onRetryClick = if (!enabled || sections.isEmpty()) null else ({
                if (sections.size == 1) target = sections.single() else choosing = true
            }),
        )
    }
    if (choosing) AppListDialog(
        show = true,
        title = action,
        items = sections.map { AppDialogListItem(text = sectionLabel(it)) },
        onItemClick = { index -> choosing = false; target = sections[index] },
        onDismissRequest = { choosing = false },
    )
    target?.let { section ->
        StudioEntryDialog(section, null, enabled, { target = null }) { add(section, it) }
    }
}

/**
 * 空态和分组共用条目录入，保持校验和关闭行为一致。
 * @param section 存储章节
 * @param original 修改前的原文，新增时为空引用
 * @param enabled 能否提交修改
 * @param dismiss 关闭输入层
 * @param save 提交单条文本
 */
@Composable
private fun StudioEntryDialog(
    section: String,
    original: String?,
    enabled: Boolean,
    dismiss: () -> Unit,
    save: (String) -> Unit,
) {
    var text by remember(section, original) { mutableStateOf(original.orEmpty()) }
    AppInputDialog(
        show = true,
        title = if (original == null) stringResource(R.string.studio_add, sectionLabel(section))
            else stringResource(R.string.studio_edit),
        label = stringResource(R.string.studio_input),
        value = text,
        onValueChange = { text = it },
        confirmEnabled = enabled && text.isNotBlank() && text != original,
        confirmText = stringResource(R.string.ai_memory_save),
        onDismissRequest = dismiss,
        onCancel = dismiss,
        onConfirm = { value ->
            dismiss()
            save(value)
        },
    )
}

/**
 * @param section 存储中的章节标题
 * @return 当前语言对应的显示名称
 */
@Composable
private fun sectionLabel(section: String): String = when (section) {
    Codec.FOCUS_SECTION_ACTIVE -> stringResource(R.string.studio_active)
    Codec.FOCUS_SECTION_CONTEXT -> stringResource(R.string.studio_context)
    Codec.FOCUS_SECTION_SEEDS -> stringResource(R.string.studio_seeds)
    Codec.MEMORY_SECTION_CORE -> stringResource(R.string.studio_core)
    Codec.RAPPORT_SECTION_BOUNDARIES -> stringResource(R.string.studio_boundaries)
    Codec.RAPPORT_SECTION_STYLE -> stringResource(R.string.studio_style)
    Codec.RAPPORT_SECTION_CALIBRATION -> stringResource(R.string.studio_feedback)
    else -> if (section.isEmpty()) stringResource(R.string.studio_other) else section
}

/**
 * 按行号及原文校验单条编辑，保留未选中的章节和代码围栏。
 * @param section 文档内章节名
 * @param rows 章节条目
 * @param enabled 是否可修改
 * @param submit 向原始文档应用变更
 */
@Composable
private fun MindSection(
    section: String,
    rows: List<MindSectionEntry>,
    enabled: Boolean,
    submit: ((String) -> String) -> Unit,
) {
    val title = sectionLabel(section)
    val context = LocalContext.current
    var menu by remember(rows) { mutableStateOf<MindSectionEntry?>(null) }
    var editing by remember(rows) { mutableStateOf(false) }
    var target by remember(rows) { mutableStateOf<MindSectionEntry?>(null) }
    var deleting by remember(rows) { mutableStateOf<MindSectionEntry?>(null) }
    AppPreferenceCategory(title) {
        if (section.isNotBlank() && enabled) {
            AppCategoryTextButton(stringResource(R.string.studio_new)) {
                target = null
                editing = true
            }
        }
    }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            if (rows.isEmpty()) item {
                AppBasicComponent(title = stringResource(when (section) {
                    Codec.FOCUS_SECTION_ACTIVE -> R.string.studio_none_active
                    Codec.FOCUS_SECTION_CONTEXT -> R.string.studio_none_context
                    Codec.FOCUS_SECTION_SEEDS -> R.string.studio_none_seeds
                    else -> R.string.studio_none
                }), titleColor = AppColors.onSurfaceVariantSummary, onClick = {
                    target = null
                    editing = true
                }, enabled = enabled)
            }
            rows.forEach { row ->
                item(key = row.startLine) {
                    AppBasicComponent(
                        title = if (row.isBullet) "•  " + row.text else row.text,
                        enabled = enabled,
                        modifier = Modifier.combinedClickable(
                            enabled = enabled,
                            onClick = { target = row; editing = true },
                            onLongClick = { menu = row },
                        ),
                    )
                }
            }
        }
    }
    menu?.let { row ->
        AppListDialog(
            show = true,
            title = title,
            items = listOf(R.string.studio_edit, R.string.studio_copy, R.string.ai_memory_delete_action)
                .map { AppDialogListItem(text = stringResource(it)) },
            onDismissRequest = { menu = null },
            onItemClick = { index ->
                menu = null
                when (index) {
                    0 -> { target = row; editing = true }
                    1 -> context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(title, row.text))
                    2 -> deleting = row
                }
            },
        )
    }
    if (editing) {
        val row = target
        StudioEntryDialog(section, row?.text, enabled, { editing = false }) { value ->
            submit { original ->
                if (row == null) Codec.upsertSectionItem(original, section, value).content
                else Codec.replaceItem(original, row.startLine, row.endLine, row.text, value, row.isBullet)
            }
        }
    }
    deleting?.let { row ->
        AppConfirmDialog(
            show = true, title = stringResource(R.string.ai_memory_delete_scope), summary = row.text,
            onDismissRequest = { deleting = null }, onCancel = { deleting = null },
            confirmText = stringResource(R.string.ai_memory_delete_action), destructive = true,
            onConfirm = {
                deleting = null
                submit { Codec.deleteItem(it, row.startLine, row.endLine, row.text) }
            },
        )
    }
}

/**
 * 当前页操作。历史版本仅在设备内预览，恢复时复用文档版本校验。
 * @param doc 当前文档
 * @param onSettings 打开感知与通知表单
 * @param markdown 当前是否显示文档原文
 * @param enabled 菜单是否允许点击
 * @param clean 是否没有未提交的原文修改
 * @param toggle 切换阅读和原文
 * @param onClear 清空前确认
 * @param onSave 恢复版本
 */
@Composable
private fun StudioMenu(
    doc: AiMemoryScopeEntry,
    onSettings: () -> Unit,
    markdown: Boolean,
    enabled: Boolean,
    clean: Boolean,
    toggle: () -> Unit,
    onClear: (String) -> Unit,
    onSave: (AiMemoryScopeEntry, String) -> Unit,
) {
    var history by remember(doc) { mutableStateOf(false) }
    var preview by remember(doc) { mutableStateOf<String?>(null) }
    val actions = listOfNotNull(
        AppDropdownItem(stringResource(if (markdown) R.string.studio_read else R.string.studio_markdown), icon = { AppMenuIcon(Icons.drawable.ic_tabler_pencil, it) }, onClick = toggle),
        AppDropdownItem(stringResource(R.string.studio_history), icon = { AppMenuIcon(R.drawable.ic_tabler_history, it) }, enabled = clean, onClick = { history = true }),
        AppDropdownItem(stringResource(R.string.studio_settings), icon = { AppMenuIcon(Icons.drawable.ic_tabler_adjustments_horizontal, it) }, onClick = onSettings),
        if (doc.content.isNotEmpty()) AppDropdownItem(
            stringResource(R.string.studio_clear), icon = { AppMenuIcon(Icons.drawable.ic_tabler_trash, it) }, onClick = { onClear(doc.storageKey) }, alert = true, enabled = clean,
        ) else null,
    )
    AppIconDropdownMenu(enabled = enabled, group = AppDropdownGroup(items = actions), collapseOnSelection = true) {
        CommonIcon(modifier = Modifier.rotate(90f), painter = painterResource(R.drawable.ic_tabler_dots), contentDescription = stringResource(R.string.studio_more))
    }
    if (history) AppConfirmDialog(
        show = true, title = stringResource(R.string.studio_history),
        onDismissRequest = { history = false },
        onConfirm = { history = false }, onCancel = null,
        customContent = {
            AppColumn(modifier = Modifier.heightIn(max = EmptyCardHeight * 2).verticalScroll(rememberScrollState())) {
                if (doc.history.isEmpty()) EmptyData(
                    modifier = Modifier.height(EmptyCardHeight), message = R.string.studio_no_history, subtitle = null,
                )
                doc.history.forEachIndexed { index, content ->
                    AppBasicComponent(
                        title = stringResource(R.string.studio_version, index + 1),
                        summary = content.take(70),
                        onClick = { history = false; preview = content },
                    )
                }
            }
        },
    )
    preview?.let { text ->
        AppConfirmDialog(
            show = true, title = stringResource(R.string.studio_history),
            onDismissRequest = { preview = null; history = true },
            onCancel = { preview = null; history = true },
            confirmText = stringResource(R.string.studio_restore),
            onConfirm = { preview = null; onSave(doc, text) },
            customContent = {
                AppText(text, modifier = Modifier.heightIn(max = EmptyCardHeight * 2).verticalScroll(rememberScrollState()))
            },
        )
    }
}
