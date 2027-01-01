package com.joker.defthand.feature.record.impl.component

import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.record.impl.service.playbackPermissionError
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.service.window.WindowScrim
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.core.ui.component.floating.AppFloatingPanel
import com.joker.defthand.core.ui.component.floating.AppFloatingStage
import com.joker.defthand.core.ui.component.floating.FloatingBallSize
import com.joker.defthand.core.ui.component.floating.FloatingDock
import com.joker.defthand.core.ui.component.floating.FloatingEdgeMargin
import com.joker.defthand.feature.main.api.model.WorkspaceMode
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.preview.previewCategories
import com.joker.defthand.feature.record.api.preview.previewMacros
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.record.impl.R
import com.joker.defthand.feature.record.impl.service.RecordTrackOverlay
import com.joker.defthand.feature.record.impl.service.RecordOverlayController
import com.joker.defthand.core.ui.component.text.AppText

/** 面板默认高度与最小尺寸，与参考实现一致。 */
private val PanelDefaultHeight = 320.dp
private val PanelMinWidth = 280.dp
private val PanelMinHeight = 200.dp

/**
 * 录制悬浮窗内容。
 *
 * 以悬浮球与宏管理面板两种形态共存于同一窗口，共用连续的圆角和尺寸过渡：
 * 收起时为圆形悬浮球；展开时显示宏列表，点击宏进入详情。
 *
 * 窗口由进程级服务直接持有，宏与分类状态在窗口根读取一次后向下传递，子组件只接收数据与回调。
 *
 * @param expanded 面板是否展开
 * @param onMinimizeToggle 展开/收起切换回调
 * @param onRequestFocus 输入框焦点变化回调，用于动态切换窗口可获焦以弹出输入法
 * @param onExit 关闭悬浮窗回调
 * @author Joker.X
 */
@Composable
fun RecordOverlayWindow(
    expanded: Boolean,
    onMinimizeToggle: (Boolean) -> Unit,
    onRequestFocus: (Boolean) -> Unit,
    onExit: () -> Unit,
) {
    val macros by RecordMacroState.macrosFlow.collectAsState()
    val selectedMacroId by RecordMacroState.selectedMacroIdFlow.collectAsState()
    val categories by RecordMacroState.categoriesFlow.collectAsState()
    val recording by RecordMacroState.recordingFlow.collectAsState()
    val naming by RecordMacroState.namingFlow.collectAsState()
    RecordPanel(
        macros, selectedMacroId, categories, onMinimize = { onMinimizeToggle(false) },
        onRequestFocus = onRequestFocus, onExit = onExit, expanded = expanded,
        onExpand = { onMinimizeToggle(true) },
        recording = recording != null, suggestedName = naming?.suggestedName,
    )
}

/**
 * 悬浮球。
 *
 * 点击展开宏管理面板。
 *
 * @param modifier 点击和拖动区域
 * @author Joker.X
 */
@Composable
fun RecordBall(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(FloatingBallSize),
        contentAlignment = Alignment.Center,
    ) {
        CommonIcon(
            resId = WorkspaceMode.RECORD.iconResId,
            contentDescription = stringResource(RecordRes.string.record_overlay_title),
            tint = AppColors.primary,
        )
    }
}

/**
 * 宏管理面板。
 *
 * 只接收可渲染数据与回调，宏与分类由窗口根统一读取，便于以静态数据预览。
 *
 * @param expanded 面板是否展开
 * @param onExpand 展开事件
 * @param recording 是否处于录制会话中
 * @param suggestedName 保存阶段的建议名称
 * @param macros 全部宏
 * @param selectedMacroId 当前选中的宏标识
 * @param categories 用户自建分类
 * @param onMinimize 收起为悬浮球
 * @param onRequestFocus 输入框焦点变化回调
 * @param onExit 关闭悬浮窗
 * @author Joker.X
 */
@Composable
private fun RecordPanel(
    macros: List<RecordMacro>,
    selectedMacroId: String?,
    categories: List<RecordCategory>,
    onMinimize: () -> Unit,
    onRequestFocus: (Boolean) -> Unit,
    onExit: () -> Unit,
    expanded: Boolean = true,
    onExpand: () -> Unit = {},
    recording: Boolean = false,
    suggestedName: String? = null,
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    // 舞台两侧各有统一透明边距，面板宽度需扣除后仍保持可见边距。
    val maxWidth = (configuration.screenWidthDp - 2 * FloatingEdgeMargin.value).coerceAtLeast(0f)
    var panelWidthDp by remember(maxWidth) { mutableFloatStateOf(minOf(maxWidth, 340f)) }
    var panelHeightDp by remember { mutableFloatStateOf(PanelDefaultHeight.value) }
    var tab by remember { mutableIntStateOf(0) }
    var filterId by remember { mutableStateOf(RecordMacroState.ALL_CATEGORY_ID) }
    var detail by remember { mutableStateOf(false) }
    var resized by remember { mutableStateOf(false) }
    val current = macros.firstOrNull { it.id == selectedMacroId }?.takeIf { detail }
    val ids = listOf(RecordMacroState.ALL_CATEGORY_ID) + categories.map { it.id }
    val labels = listOf(stringResource(R.string.impl_record_window_ungrouped)) + categories.map { it.name }
    val fields = macros.map { it.panelFields(ids) }
    // 系统窗口仅在输入框持有焦点时接收键盘事件。
    DisposableEffect(Unit) { onDispose { onRequestFocus(false) } }
    val limit = configuration.screenHeightDp.dp * 0.8f
    var measuredHeight by remember { mutableFloatStateOf(panelHeightDp) }
    val sizing = if (resized) {
        Modifier.height(panelHeightDp.dp.coerceAtMost(limit))
    } else {
        Modifier.heightIn(max = limit)
    }
    // 取消录制的反向过渡仍从操作条起步，手动最小化才切回管理球。
    var showBar by remember { mutableStateOf(false) }
    LaunchedEffect(recording, expanded) {
        if (recording || !expanded) showBar = recording
    }
    val focusModifier = Modifier.onFocusChanged { onRequestFocus(it.hasFocus) }.focusGroup()
    // 同一窗口内连续变换，取消录制和保存完成后返回原列表。
    MacroStage(
        expanded = expanded && (!recording || suggestedName != null),
        onMinimize = onMinimize, saving = suggestedName != null,
        onExpand = onExpand, detail = current != null, tab = tab,
        systemWindow = true, animatePanelSize = !resized || recording,
        recordingBar = if (!expanded || (!recording && !showBar)) null else {
            {
                val defaultName = stringResource(RecordRes.string.record_default_macro_name, RecordMacroState.nextMacroIndex())
                RecordRecordingBarWindow(
                    modifier = LocalWindowGesture.current,
                    onCancel = RecordMacroState::cancelRecording,
                    onRestart = {
                        RecordTrackOverlay.clear()
                        RecordMacroState.restartRecording()
                    },
                    onSave = { RecordMacroState.requestSave(defaultName) },
                )
            }
        },
    ) {
        if (suggestedName != null) {
            MacroSavePanel(
                suggestedName = suggestedName,
                categories = ids.zip(labels),
                onAdd = { RecordMacroState.addCategory(it).id },
                onCancel = RecordMacroState::cancelNaming,
                onSave = RecordMacroState::confirmNaming,
                modifier = Modifier.width(panelWidthDp.dp).heightIn(max = limit).then(focusModifier),
                drag = LocalWindowGesture.current,
            )
            return@MacroStage
        }
        Box(
            modifier = Modifier.width(panelWidthDp.dp)
                .onSizeChanged { measuredHeight = with(density) { it.height.toDp().value } }
                .then(sizing),
        ) {
            MacroManagementPanel(
                fields, labels, ids.indexOf(filterId).coerceAtLeast(0), current?.panelFields(ids),
                current?.id, tab, onTab = { tab = it }, onSelect = { filterId = ids[it] },
                onAddGroup = { name ->
                    val id = RecordMacroState.addCategory(name).id
                    if (current == null) filterId = id else RecordMacroState.setMacroCategory(current.id, id)
                },
                onChange = { current?.applyFields(current.panelFields(ids), it, ids) },
                onBack = { detail = false },
                onDelete = { detail = false; current?.let { RecordMacroState.deleteMacro(it.id) } },
                onOpen = { RecordMacroState.selectMacro(macros[it].id); detail = true },
                onRecord = { if (!recording) RecordOverlayController.startCapture() },
                onMinimize = onMinimize, onExit = onExit,
                modifier = focusModifier,
                drag = LocalWindowGesture.current,
            )
            // 右下角缩放手柄，拖动改变面板尺寸（窗口按内容尺寸自适应）
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(24.dp)
                    .pointerInput(configuration.screenHeightDp, maxWidth) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            if (!resized) {
                                panelHeightDp = measuredHeight
                                resized = true
                            }
                            with(density) {
                                panelWidthDp = (panelWidthDp + dragAmount.x.toDp().value)
                                    .coerceIn(minOf(PanelMinWidth.value, maxWidth), maxWidth)
                                panelHeightDp = (panelHeightDp + dragAmount.y.toDp().value)
                                    .coerceIn(minOf(PanelMinHeight.value, configuration.screenHeightDp.toFloat()), configuration.screenHeightDp.toFloat())
                            }
                        }
                    },
            ) {
                val accent = windowAccent()
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawPath(
                        path = Path().apply {
                            moveTo(size.width, size.height - 12.dp.toPx())
                            lineTo(size.width, size.height)
                            lineTo(size.width - 12.dp.toPx(), size.height)
                            close()
                        },
                        color = accent.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}

/**
 * 转换宏字段，分类顺序以当前列表为准。
 * @param ids 分类标识，首项为未分类
 * @return 面板可编辑字段
 */
private fun RecordMacro.panelFields(ids: List<String>) = MacroFields(
    name, ids.indexOf(categoryId).coerceAtLeast(0), enabled, playback.showTrack,
    playback.speed, playback.repeatCount, playback.delaySeconds, appearance.size, appearance.alpha,
)

/**
 * 按变更字段提交，避免覆盖同时更新的录制步骤。
 * @param old 编辑前字段
 * @param next 编辑后字段
 * @param ids 与界面同一帧的分类标识
 */
private fun RecordMacro.applyFields(old: MacroFields, next: MacroFields, ids: List<String>) {
    if (old.name != next.name) RecordMacroState.renameMacro(id, next.name)
    if (old.category != next.category) RecordMacroState.setMacroCategory(id, ids[next.category])
    if (old.enabled != next.enabled) {
        // 系统悬浮窗没有页面弹层宿主，缺少能力时保留关闭状态并提示授权入口。
        val missing = if (next.enabled) playbackPermissionError() else null
        if (missing == null) RecordMacroState.setMacroEnabled(id, next.enabled)
        else RuleToast.show(AppRuntimeContext.application.getString(missing))
    }
    val settings = playback.copy(
        showTrack = next.track, speed = next.speed, repeatCount = next.repeat, delaySeconds = next.delay,
    )
    if (settings != playback) RecordMacroState.setPlayback(id, settings)
    val style = appearance.copy(size = next.size, alpha = next.opacity)
    if (style != appearance) RecordMacroState.setAppearance(id, style)
}

/**
 * 悬浮球窗口预览。
 *
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RecordBallWindowPreview() {
    AppTheme {
        AppFloatingStage(false, {}, systemWindow = true, compact = { RecordBall() }) {}
    }
}

/**
 * 面板窗口预览。
 *
 * 以静态预览数据渲染，预览期间不读取进程级宏状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RecordPanelWindowPreview() {
    AppTheme {
        RecordPanel(
            macros = previewMacros,
            selectedMacroId = previewMacros.first().id,
            categories = previewCategories,
            onMinimize = {},
            onRequestFocus = {},
            onExit = {},
        )
    }
}

/**
 * 宏列表、分类编辑与详情的统一面板。
 * @param fields 宏列表
 * @param labels 分类名称
 * @param filter 列表筛选索引
 * @param current 详情字段，空值表示列表
 * @param selectedKey 详情身份标识
 * @param tab 详情标签索引
 * @param onTab 切换标签
 * @param onSelect 筛选分类
 * @param onAddGroup 新增分类
 * @param onChange 更新宏字段
 * @param onBack 返回列表
 * @param onDelete 删除宏
 * @param onOpen 打开宏详情
 * @param onRecord 开始录制
 * @param onMinimize 最小化
 * @param onExit 关闭窗口
 * @param modifier 面板焦点与尺寸约束
 * @param drag 标题拖动区域
 */
@Composable
fun MacroManagementPanel(
    fields: List<MacroFields>,
    labels: List<String>,
    filter: Int,
    current: MacroFields?,
    selectedKey: String?,
    tab: Int,
    onTab: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onAddGroup: (String) -> Unit,
    onChange: (MacroFields) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onOpen: (Int) -> Unit,
    onRecord: () -> Unit,
    onMinimize: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    drag: Modifier = Modifier,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var groupName by rememberSaveable { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val addGroup = {
        focus.clearFocus()
        groupName = ""
        adding = true
    }
    AppFloatingPanel(
        title = stringResource(when {
            adding -> R.string.impl_record_window_add_group
            current != null -> R.string.impl_record_window_detail
            else -> R.string.impl_record_window_macros
        }),
        icon = WorkspaceMode.RECORD.iconResId,
        collapseLabel = stringResource(com.joker.defthand.core.service.R.string.service_rule_overlay_minimize),
        onCollapse = { focus.clearFocus(); onMinimize() },
        onClose = { focus.clearFocus(); onExit() },
        headerModifier = drag,
        contentKey = Triple(selectedKey, adding, tab),
        modifier = modifier,
    ) {
        when {
            adding -> MacroNaming(
                groupName, { groupName = it }, true, labels,
                onCancel = { adding = false },
            ) { name ->
                onAddGroup(name)
                adding = false
            }
            current != null -> key(selectedKey) {
                MacroEditor(
                    current, tab, { focus.clearFocus(); onTab(it) }, labels, addGroup,
                    onChange = onChange,
                    onBack = { focus.clearFocus(); onBack() },
                    onDelete = onDelete,
                )
            }
            else -> {
                // 管理面板展示最近一次窗口失败原因，避免后台提示被系统拦截。
                val failureMessage by RecordOverlayController.failureMessage.collectAsState()
                failureMessage?.let { AppText(stringResource(it)) }
                MacroList(
                    fields, labels, filter, onSelect, addGroup,
                    onOpen = { onTab(0); onOpen(it) },
                    onRecord = onRecord,
                )
            }
        }
    }
}

/**
 * 管理球、录制条和宏面板的形态切换。
 * @param expanded 是否展开面板
 * @param onExpand 点击管理球
 * @param onMinimize 收起面板
 * @param saving 是否处于录制保存阶段
 * @param detail 是否进入详情
 * @param tab 详情标签
 * @param systemWindow 是否由系统定位
 * @param animatePanelSize 自动测量时启用高度过渡
 * @param recordingBar 录制期间替代管理球的操作条
 * @param panel 展开内容
 */
@Composable
fun MacroStage(
    expanded: Boolean,
    onExpand: () -> Unit,
    onMinimize: () -> Unit,
    saving: Boolean,
    detail: Boolean = false,
    tab: Int = 0,
    systemWindow: Boolean = false,
    animatePanelSize: Boolean = true,
    recordingBar: (@Composable () -> Unit)? = null,
    panel: @Composable () -> Unit,
) {
    val radius = when {
        !detail -> RadiusExtraLarge
        tab == 1 -> RadiusMedium
        else -> RadiusLarge
    }
    // 最小化保留输入，管理和录制命名切换时隔离草稿。
    val draft = key(saving) { rememberSaveableStateHolder() }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    WindowScrim(expanded) {
        focus.clearFocus()
        onMinimize()
    }
    AppFloatingStage(
        expanded, onExpand, systemWindow = systemWindow, panelRadius = radius,
        animatePanelSize = animatePanelSize,
        dimWhenIdle = recordingBar == null, tuckWhenIdle = recordingBar == null,
        dock = if (recordingBar != null) FloatingDock.Free else FloatingDock.Inertia,
        compactWidth = if (recordingBar != null) RecordingBarWidth else FloatingBallSize,
        compact = {
            if (recordingBar != null) recordingBar() else RecordBall(LocalWindowGesture.current)
        },
        panel = {
            draft.SaveableStateProvider("panel", panel)
        },
    )
}
