package com.joker.defthand.feature.record.impl.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.feature.record.api.preview.previewCategories
import com.joker.defthand.feature.record.api.preview.previewMacros
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import io.github.suqi8.coui.kmp.squircle.squircleBorder
import io.github.suqi8.coui.kmp.squircle.squircleSurface

/** 悬浮球直径。 */
private val BallSize = 56.dp

/** 面板左栏宽度，与参考实现一致。 */
private val PanelLeftWidth = 130.dp

/** 面板默认高度与最小尺寸，与参考实现一致。 */
private val PanelDefaultHeight = 320.dp
private val PanelMinWidth = 280.dp
private val PanelMinHeight = 200.dp

/** 悬浮球展开与收起的动画时长。 */
private const val ANIM_DURATION_IN = 220
private const val ANIM_DURATION_OUT = 160

/**
 * 录制悬浮窗内容。
 *
 * 以悬浮球与宏管理面板两种形态共存于同一窗口，通过缩放淡入淡出互为切换：
 * 收起时为半透明圆形悬浮球；展开时顶部为导航栏，左侧为分类与宏列表，右侧为分栏内容。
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
    Box(contentAlignment = Alignment.TopStart) {
        AnimatedVisibility(
            visible = !expanded,
            enter = fadeIn(tween(ANIM_DURATION_IN)) +
                scaleIn(initialScale = 0.3f, animationSpec = tween(ANIM_DURATION_IN), transformOrigin = TransformOrigin(0f, 0f)),
            exit = fadeOut(tween(ANIM_DURATION_OUT)) +
                scaleOut(targetScale = 0.3f, animationSpec = tween(ANIM_DURATION_OUT), transformOrigin = TransformOrigin(0f, 0f)),
        ) {
            RecordBall(onExpand = { onMinimizeToggle(true) })
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(ANIM_DURATION_IN)) +
                scaleIn(initialScale = 0.15f, animationSpec = tween(ANIM_DURATION_IN), transformOrigin = TransformOrigin(0f, 0f)),
            exit = fadeOut(tween(ANIM_DURATION_OUT)) +
                scaleOut(targetScale = 0.15f, animationSpec = tween(ANIM_DURATION_OUT), transformOrigin = TransformOrigin(0f, 0f)),
        ) {
            RecordPanel(
                macros = macros,
                selectedMacroId = selectedMacroId,
                categories = categories,
                onMinimize = { onMinimizeToggle(false) },
                onRequestFocus = onRequestFocus,
                onExit = onExit,
            )
        }
    }
}

/**
 * 悬浮球。
 *
 * 半透明圆形应用图标，可拖动可点击；点击展开面板。
 *
 * @param onExpand 展开回调
 * @author Joker.X
 */
@Composable
private fun RecordBall(onExpand: () -> Unit) {
    Box(
        modifier = Modifier
            .size(BallSize)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onExpand,
            )
            .then(LocalWindowGesture.current),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(CoreRes.drawable.ic_logo),
            contentDescription = stringResource(RecordRes.string.record_overlay_title),
            modifier = Modifier
                .size(BallSize)
                .clip(CircleShape),
            alpha = 0.5f,
        )
    }
}

/**
 * 宏管理面板。
 *
 * 只接收可渲染数据与回调，宏与分类由窗口根统一读取，便于以静态数据预览。
 *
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
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val maxWidth = configuration.screenWidthDp.toFloat()
    var panelWidthDp by remember { mutableFloatStateOf(maxWidth * 0.95f) }
    var panelHeightDp by remember { mutableFloatStateOf(PanelDefaultHeight.value) }
    var tabIndex by remember { mutableIntStateOf(0) }
    val selectedMacro = macros.firstOrNull { it.id == selectedMacroId }

    Box(
        modifier = Modifier
            .size(width = panelWidthDp.dp, height = panelHeightDp.dp)
            .squircleSurface(
                color = WindowPalette.surface.copy(alpha = 0.95f),
                cornerRadius = 12.dp,
            )
            .squircleBorder(
                width = 1.dp,
                color = WindowPalette.border,
                cornerRadius = 12.dp,
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            RecordHeader(
                brand = stringResource(RecordRes.string.record_overlay_brand),
                brandSuffix = stringResource(RecordRes.string.record_overlay_brand_suffix),
                minimalIcon = painterResource(RecordRes.drawable.ic_tabler_minus),
                closeIcon = painterResource(CoreRes.drawable.ic_tabler_x),
                dragModifier = LocalWindowGesture.current,
                onMinimize = onMinimize,
                onExit = onExit,
            )
            Row(modifier = Modifier.weight(1f)) {
                RecordMacroSidebar(
                    macros = macros,
                    selectedMacroId = selectedMacroId,
                    categories = categories,
                    onMinimize = onMinimize,
                )
                RecordDetailColumn(
                    macro = selectedMacro,
                    categories = categories,
                    tabIndex = tabIndex,
                    onTabSelect = { tabIndex = it },
                    onRequestFocus = onRequestFocus,
                    onExit = onExit,
                )
            }
        }
        // 右下角缩放手柄，拖动改变面板尺寸（窗口按内容尺寸自适应）
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(24.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        with(density) {
                            panelWidthDp = (panelWidthDp + dragAmount.x.toDp().value)
                                .coerceIn(PanelMinWidth.value, maxWidth)
                            panelHeightDp = (panelHeightDp + dragAmount.y.toDp().value)
                                .coerceIn(PanelMinHeight.value, configuration.screenHeightDp.toFloat())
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

/**
 * 面板左栏：分类筛选、宏列表与新建入口。
 *
 * @param macros 全部宏
 * @param selectedMacroId 当前选中的宏标识
 * @param categories 用户自建分类
 * @param onMinimize 开始录制后收起面板
 * @author Joker.X
 */
@Composable
private fun RecordMacroSidebar(
    macros: List<RecordMacro>,
    selectedMacroId: String?,
    categories: List<RecordCategory>,
    onMinimize: () -> Unit,
) {
    var categoryFilter by remember { mutableStateOf(RecordMacroState.ALL_CATEGORY_ID) }
    val allLabel = stringResource(RecordRes.string.record_category_all)
    val visibleMacros = if (categoryFilter == RecordMacroState.ALL_CATEGORY_ID) {
        macros
    } else {
        macros.filter { it.categoryId == categoryFilter }
    }

    Column(
        modifier = Modifier
            .width(PanelLeftWidth)
            .fillMaxHeight()
            .background(WindowPalette.surfaceDeep.copy(alpha = 0.8f)),
    ) {
        RecordSegment(
            options = listOf(allLabel) + categories.map { it.name },
            selectedOption = if (categoryFilter == RecordMacroState.ALL_CATEGORY_ID) {
                allLabel
            } else {
                categories.firstOrNull { it.id == categoryFilter }?.name ?: allLabel
            },
            onOptionSelect = { label ->
                categoryFilter = if (label == allLabel) {
                    RecordMacroState.ALL_CATEGORY_ID
                } else {
                    categories.firstOrNull { it.name == label }?.id ?: RecordMacroState.ALL_CATEGORY_ID
                }
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            scrollable = true,
            compact = true,
            plain = true,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            if (visibleMacros.isEmpty()) {
                AppText(
                    text = stringResource(RecordRes.string.record_empty_macros),
                    color = WindowPalette.onSurfaceSecondary,
                    style = AppTextStyles.body1.copy(fontSize = 11.sp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            visibleMacros.forEach { macro ->
                RecordSideRow(
                    label = macro.name,
                    active = macro.id == selectedMacroId,
                    enabled = macro.enabled,
                    onClick = { RecordMacroState.selectMacro(macro.id) },
                )
            }
        }
        RecordSideActionRow(
            label = stringResource(RecordRes.string.record_panel_new_macro),
            icon = painterResource(CoreRes.drawable.ic_tabler_plus),
            onClick = {
                // 开始录制后收起面板，让用户直接操作目标应用
                RecordMacroState.startRecording()
                onMinimize()
            },
        )
    }
}

/**
 * 面板右栏：分栏页签与内容。
 *
 * @param macro 当前选中的宏，为空时提示先选择
 * @param categories 用户自建分类
 * @param tabIndex 当前分栏下标
 * @param onTabSelect 分栏切换回调
 * @param onRequestFocus 输入框焦点变化回调
 * @param onExit 关闭悬浮窗
 * @author Joker.X
 */
@Composable
private fun RecordDetailColumn(
    macro: RecordMacro?,
    categories: List<RecordCategory>,
    tabIndex: Int,
    onTabSelect: (Int) -> Unit,
    onRequestFocus: (Boolean) -> Unit,
    onExit: () -> Unit,
) {
    val tabs = listOf(
        stringResource(RecordRes.string.record_tab_basic),
        stringResource(RecordRes.string.record_tab_playback),
        stringResource(RecordRes.string.record_tab_appearance),
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        RecordSegment(
            options = tabs,
            selectedOption = tabs.getOrElse(tabIndex) { tabs.first() },
            onOptionSelect = { label -> onTabSelect(tabs.indexOf(label).coerceAtLeast(0)) },
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            when (tabIndex) {
                0 -> RecordBasicTab(macro = macro, categories = categories, onRequestFocus = onRequestFocus)
                1 -> RecordPlaybackTab(macro = macro, onRequestFocus = onRequestFocus)
                else -> RecordAppearanceTab(macro = macro)
            }
        }
    }
}

/**
 * 信息分栏：名称、分类、启用与删除。
 *
 * @param macro 当前宏，为空时提示先选择
 * @param categories 用户自建分类
 * @param onRequestFocus 输入框焦点变化回调
 * @author Joker.X
 */
@Composable
private fun RecordBasicTab(macro: RecordMacro?, categories: List<RecordCategory>, onRequestFocus: (Boolean) -> Unit) {
    if (macro == null) {
        AppText(
            text = stringResource(RecordRes.string.record_panel_select_hint),
            color = WindowPalette.onSurfaceSecondary,
            style = AppTextStyles.body1.copy(fontSize = 11.sp),
        )
        return
    }
    val allLabel = stringResource(RecordRes.string.record_category_all)
    var name by remember(macro.id) { mutableStateOf(macro.name) }
    val nameFocusRequester = remember { FocusRequester() }

    RecordFieldLabel(stringResource(RecordRes.string.record_field_name))
    Spacer(modifier = Modifier.height(6.dp))
    RecordDarkTextField(
        value = name,
        onValueChange = { name = it },
        onFocusChanged = { focused ->
            onRequestFocus(focused)
            if (!focused) {
                RecordMacroState.renameMacro(macro.id, name.ifBlank { macro.name })
            }
        },
        focusRequesterModifier = Modifier.focusRequester(nameFocusRequester),
        textSizeSp = 14f,
    )
    Spacer(modifier = Modifier.height(16.dp))
    RecordFieldLabel(stringResource(RecordRes.string.record_field_category))
    Spacer(modifier = Modifier.height(6.dp))
    RecordSegment(
        options = listOf(allLabel) + categories.map { it.name },
        selectedOption = if (macro.categoryId == RecordMacroState.ALL_CATEGORY_ID) {
            allLabel
        } else {
            categories.firstOrNull { it.id == macro.categoryId }?.name ?: allLabel
        },
        onOptionSelect = { label ->
            val targetId = if (label == allLabel) {
                RecordMacroState.ALL_CATEGORY_ID
            } else {
                categories.firstOrNull { it.name == label }?.id ?: RecordMacroState.ALL_CATEGORY_ID
            }
            RecordMacroState.setMacroCategory(macro.id, targetId)
        },
        scrollable = true,
        compact = true,
        plain = true,
    )
    Spacer(modifier = Modifier.height(16.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(
            text = stringResource(RecordRes.string.record_field_enabled_inline),
            color = WindowPalette.onSurface,
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        RecordSwitch(
            checked = macro.enabled,
            onCheckedChange = { RecordMacroState.setMacroEnabled(macro.id, it) },
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    RecordOutlineButton(
        label = stringResource(RecordRes.string.record_action_delete),
        contentColor = WindowPalette.danger,
        borderColor = WindowPalette.danger.copy(alpha = 0.5f),
        onClick = { RecordMacroState.deleteMacro(macro.id) },
    )
    Spacer(modifier = Modifier.height(12.dp))
}

/**
 * 设置分栏：操作轨迹、执行速度、执行次数与执行延迟。
 *
 * 执行速度、次数与延迟使用参考实现的数字进步器加减，只作用于当前选中的宏。
 *
 * @param macro 当前宏，为空时提示先选择
 * @param onRequestFocus 数字输入框焦点变化回调
 * @author Joker.X
 */
@Composable
private fun RecordPlaybackTab(macro: RecordMacro?, onRequestFocus: (Boolean) -> Unit) {
    if (macro == null) {
        AppText(
            text = stringResource(RecordRes.string.record_panel_select_hint),
            color = WindowPalette.onSurfaceSecondary,
            style = AppTextStyles.body1.copy(fontSize = 11.sp),
        )
        return
    }
    val playback = macro.playback
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(
            text = stringResource(RecordRes.string.record_field_show_track),
            color = WindowPalette.onSurface,
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        RecordSwitch(
            checked = playback.showTrack,
            onCheckedChange = { RecordMacroState.setPlayback(macro.id, playback.copy(showTrack = it)) },
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    RecordStepperRow(
        label = stringResource(RecordRes.string.record_field_speed),
        value = playback.speed,
        range = 1..10,
        onValueChange = { RecordMacroState.setPlayback(macro.id, playback.copy(speed = it)) },
        onRequestFocus = onRequestFocus,
    )
    RecordStepperRow(
        label = stringResource(RecordRes.string.record_field_repeat),
        value = playback.repeatCount,
        range = 1..99,
        onValueChange = { RecordMacroState.setPlayback(macro.id, playback.copy(repeatCount = it)) },
        onRequestFocus = onRequestFocus,
    )
    RecordStepperRow(
        label = stringResource(RecordRes.string.record_field_delay),
        value = playback.delaySeconds,
        range = 0..60,
        onValueChange = { RecordMacroState.setPlayback(macro.id, playback.copy(delaySeconds = it)) },
        onRequestFocus = onRequestFocus,
    )
}

/**
 * 数字设置行：左侧名称，右侧进步器。
 *
 * @param label 设置项名称
 * @param value 当前值
 * @param range 取值范围
 * @param onValueChange 值变化回调
 * @param onRequestFocus 数字输入框焦点变化回调
 * @author Joker.X
 */
@Composable
private fun RecordStepperRow(
    label: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    onRequestFocus: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(
            text = label,
            color = WindowPalette.onSurface,
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        RecordNumberStepper(
            value = value,
            onValueChange = { onValueChange(it.coerceIn(range.first, range.last)) },
            onFocusChanged = onRequestFocus,
        )
    }
}

/**
 * 外观分栏：按键大小与按键透明度。
 *
 * @param macro 当前宏，为空时提示先选择
 * @author Joker.X
 */
@Composable
private fun RecordAppearanceTab(macro: RecordMacro?) {
    if (macro == null) {
        AppText(
            text = stringResource(RecordRes.string.record_panel_select_hint),
            color = WindowPalette.onSurfaceSecondary,
            style = AppTextStyles.body1.copy(fontSize = 11.sp),
        )
        return
    }
    val appearance = macro.appearance
    // 与设置页保持一致：普通行排布，不使用背景卡片
    RecordSliderRow(
        label = stringResource(RecordRes.string.record_field_button_size),
        value = appearance.size,
        range = 60..160,
        valueText = "${appearance.size}%",
        onValueChange = { RecordMacroState.setAppearance(macro.id, appearance.copy(size = it)) },
    )
    Spacer(modifier = Modifier.height(4.dp))
    RecordSliderRow(
        label = stringResource(RecordRes.string.record_field_button_alpha),
        value = appearance.alpha,
        range = 20..100,
        valueText = "${appearance.alpha}%",
        onValueChange = { RecordMacroState.setAppearance(macro.id, appearance.copy(alpha = it)) },
    )
}

/**
 * 悬浮球窗口深色预览。
 *
 * 悬浮窗外观固定为深色，只提供深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RecordBallWindowPreviewDark() {
    AppTheme(darkTheme = true) {
        RecordBall(onExpand = {})
    }
}

/**
 * 面板窗口深色预览。
 *
 * 以静态预览数据渲染，预览期间不读取进程级宏状态。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RecordPanelWindowPreviewDark() {
    AppTheme(darkTheme = true) {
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
