package com.joker.defthand.feature.record.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.ShapeLarge
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconButton
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.floating.AppFloatingAction
import com.joker.defthand.core.ui.component.floating.AppFloatingButton
import com.joker.defthand.core.ui.component.floating.AppFloatingHost
import com.joker.defthand.core.ui.component.floating.AppFloatingPanel
import com.joker.defthand.core.ui.component.floating.FloatingButtonTone
import com.joker.defthand.core.ui.component.floating.floatingSurfaceColor
import com.joker.defthand.core.ui.component.input.AppTextField
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppStepperPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.main.api.model.WorkspaceMode
import com.joker.defthand.feature.record.impl.R
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * 宏面板的可编辑字段，持久化标识由宿主持有。
 * @param name 名称
 * @param category 分类下标
 * @param enabled 是否显示快捷按钮
 * @param track 是否显示轨迹
 * @param speed 回放倍速
 * @param repeat 重复次数
 * @param delay 启动延迟秒数
 * @param size 快捷按钮大小百分比
 * @param opacity 背景不透明度百分比
 */
data class MacroFields(
    val name: String,
    val category: Int,
    val enabled: Boolean = true,
    val track: Boolean = false,
    val speed: Int = 1,
    val repeat: Int = 1,
    val delay: Int = 0,
    val size: Int = 100,
    val opacity: Int = 100,
)


/**
 * 共享宏列表与分类筛选，选中项由宿主映射到业务标识。
 * @param macros 宏字段
 * @param categories 未分类及自定义分类
 * @param filter 筛选下标
 * @param onSelect 切换筛选
 * @param onAdd 新增分类
 * @param onOpen 打开宏
 * @param onRecord 新建录制
 */
@Composable
fun MacroList(
    macros: List<MacroFields>,
    categories: List<String>,
    filter: Int,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit,
    onOpen: (Int) -> Unit,
    onRecord: () -> Unit,
) {
    MacroFilters(listOf(stringResource(R.string.impl_record_window_all)) + categories.drop(1), filter, onSelect, onAdd)
    if (macros.none { filter == 0 || it.category == filter }) {
        AppText(stringResource(R.string.impl_record_window_empty), level = AppTextLevel.SECONDARY)
    }
    macros.forEachIndexed { index, macro ->
        if (filter == 0 || filter == macro.category) {
            val status = stringResource(if (macro.enabled) R.string.impl_record_window_enabled else R.string.impl_record_window_disabled)
            AppArrowPreference(
                title = macro.name,
                insideMargin = PaddingValues(),
                summary = "${categories[macro.category]} · $status",
                onClick = { onOpen(index) },
            )
        }
    }
    AppFloatingButton(stringResource(R.string.impl_record_window_new_record), onRecord, Modifier.fillMaxWidth())
}

/**
 * 保存录制或新增分类的单行表单。
 * @param name 名称
 * @param onName 修改名称
 * @param group 是否新增分类
 * @param reserved 保留分类名
 * @param onCancel 取消
 * @param onSave 提交有效名称
 */
@Composable
fun MacroNaming(
    name: String,
    onName: (String) -> Unit,
    group: Boolean,
    reserved: List<String>,
    onCancel: () -> Unit,
    onSave: (String) -> Unit,
) {
    val value = name.trim()
    val blocked = reserved + listOf(stringResource(R.string.impl_record_window_all), stringResource(R.string.impl_record_window_add_group))
    AppTextField(
        name, onName, Modifier.fillMaxWidth(),
        placeholder = stringResource(if (group) R.string.impl_record_window_group else R.string.impl_record_window_name),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
        AppFloatingButton(
            stringResource(R.string.impl_record_window_cancel), onCancel, Modifier.weight(1f), tone = FloatingButtonTone.Secondary,
        )
        AppFloatingButton(
            stringResource(R.string.impl_record_window_save), { onSave(value) }, Modifier.weight(1f),
            enabled = value.isNotEmpty() && (!group || value !in blocked),
        )
    }
}

/**
 * 信息、回放和外观配置，变更由宿主提交。
 * @param macro 当前宏
 * @param tab 当前标签页
 * @param onTab 切换标签页
 * @param categories 分类
 * @param onAddGroup 新建分类
 * @param onChange 提交编辑
 * @param onBack 返回列表
 * @param onDelete 删除宏
 */
@Composable
fun MacroEditor(
    macro: MacroFields,
    tab: Int,
    onTab: (Int) -> Unit,
    categories: List<String>,
    onAddGroup: () -> Unit,
    onChange: (MacroFields) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(macro.name) }
    AppSegmentButton(listOf(stringResource(R.string.impl_record_window_info), stringResource(R.string.impl_record_window_playback), stringResource(R.string.impl_record_window_appearance)), tab, onTab, Modifier.fillMaxWidth())
    when (tab) {
        0 -> {
            AppTextField(name, {
                name = it
                if (it.isNotBlank()) onChange(macro.copy(name = it))
            }, Modifier.fillMaxWidth(), placeholder = stringResource(R.string.impl_record_window_name))
            MacroGroupPicker(
                items = categories,
                selected = macro.category,
                onSelect = { onChange(macro.copy(category = it)) },
                onAdd = onAddGroup,
            )
            AppSwitchPreference(stringResource(R.string.impl_record_window_enabled), macro.enabled, { onChange(macro.copy(enabled = it)) }, insideMargin = PaddingValues())
        }
        1 -> {
            var editingField by remember { mutableIntStateOf(0) }
            Column {
                AppSwitchPreference(
                    stringResource(R.string.impl_record_window_track), macro.track, { onChange(macro.copy(track = it)) },
                    insideMargin = PaddingValues(),
                )
                PlaybackStepper(
                    editing = editingField == 1,
                    onEditingChange = { editingField = if (it) 1 else 0 },
                    value = macro.speed,
                    onValueChange = { onChange(macro.copy(speed = it)) },
                    title = stringResource(R.string.impl_record_window_speed),
                    range = 1..10,
                )
                PlaybackStepper(
                    editing = editingField == 2,
                    onEditingChange = { editingField = if (it) 2 else 0 },
                    value = macro.repeat,
                    onValueChange = { onChange(macro.copy(repeat = it)) },
                    title = stringResource(R.string.impl_record_window_repeat),
                    range = 1..99,
                )
                PlaybackStepper(
                    editing = editingField == 3,
                    onEditingChange = { editingField = if (it) 3 else 0 },
                    value = macro.delay,
                    onValueChange = { onChange(macro.copy(delay = it)) },
                    title = stringResource(R.string.impl_record_window_delay),
                    range = 0..60,
                )
            }
        }
        else -> MacroAppearance(macro, onChange)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
        AppFloatingButton(
            stringResource(R.string.impl_record_window_delete), onDelete, Modifier.weight(1f), tone = FloatingButtonTone.Danger,
        )
        AppFloatingButton(stringResource(R.string.impl_record_window_back), onBack, Modifier.weight(1f))
    }
}

/**
 * 分类筛选保持单行，新增入口固定在滚动区域外。
 * @param items 全部与用户分类
 * @param selected 当前筛选项
 * @param onSelect 切换筛选
 * @param onAdd 新建分类
 */
@Composable
internal fun MacroFilters(items: List<String>, selected: Int, onSelect: (Int) -> Unit, onAdd: () -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(selected, items.size) {
        // 新建或切换分类时，仅在标签被遮挡的情况下滚动。
        val layout = state.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.index == selected }
        if (item == null || item.offset < 0 || item.offset + item.size > layout.viewportEndOffset) {
            state.animateScrollToItem(selected)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            modifier = Modifier.weight(1f),
            state = state,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            items(items.size) { index ->
                AppChip(
                    selected = selected == index,
                    onClick = { onSelect(index) },
                    label = items[index],
                    modifier = Modifier.widthIn(max = 160.dp),
                )
            }
        }
        AppFloatingAction(CoreRes.drawable.ic_tabler_plus, stringResource(R.string.impl_record_window_add_group), onClick = onAdd)
    }
}

/**
 * 加减按钮沿用 COUI 连续步进，点按数值时就地输入。
 * @param editing 是否编辑当前参数
 * @param onEditingChange 开始或结束编辑
 * @param value 当前值
 * @param onValueChange 提交合法数值
 * @param title 参数名称
 * @param range 录制模式允许的闭区间
 */
@Composable
private fun PlaybackStepper(
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    value: Int,
    onValueChange: (Int) -> Unit,
    title: String,
    range: IntRange,
) {
    var draft by remember { mutableStateOf("") }
    if (!editing) {
        AppStepperPreference(
            value = value,
            onValueChange = onValueChange,
            title = title,
            minValue = range.first,
            maxValue = range.last,
            insideMargin = PaddingValues(),
            onValueClick = {
                draft = ""
                onEditingChange(true)
            },
        )
        return
    }
    val focus = remember { FocusRequester() }
    val commit = {
        draft.toIntOrNull()?.let { onValueChange(it.coerceIn(range)) }
        onEditingChange(false)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppText(title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        AppTextField(
            value = draft,
            onValueChange = { if (it.length <= 9 && it.all(Char::isDigit)) draft = it },
            modifier = Modifier.width(84.dp).focusRequester(focus),
            placeholder = "$value",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
        )
        AppFloatingAction(CoreRes.drawable.ic_tabler_x, stringResource(R.string.impl_record_window_cancel)) { onEditingChange(false) }
        AppFloatingAction(CoreRes.drawable.ic_tabler_check, stringResource(R.string.impl_record_window_save), AppColors.primary, commit)
    }
    LaunchedEffect(focus) { focus.requestFocus() }
}

/**
 * 复用宏快捷键的高度和背景透明度规则，固定预览槽高度防止拖动时滑块位移。
 * @param macro 当前宏
 * @param onChange 更新百分比
 */
@Composable
private fun MacroAppearance(macro: MacroFields, onChange: (MacroFields) -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(SizeIconButton * 1.6f + SpacePaddingMedium * 2).background(AppColors.primary.copy(alpha = 0.18f), ShapeLarge),
        contentAlignment = Alignment.Center,
    ) {
        MacroShortcut(
            label = macro.name, playing = false, onClick = {},
            systemWindow = true, interactive = false,
            scale = macro.size / 100f, opacity = macro.opacity / 100f,
        )
    }
    Column {
        AppSliderPreference(
            title = stringResource(R.string.impl_record_window_size),
            value = macro.size.toFloat(),
            endActions = { AppText("${macro.size}%", color = AppColors.onSurface) },
            valueRange = 60f..160f,
            onValueChange = { onChange(macro.copy(size = it.roundToInt())) },
            insideMargin = PaddingValues(),
        )
        AppSliderPreference(
            title = stringResource(R.string.impl_record_window_opacity),
            value = macro.opacity.toFloat(),
            endActions = { AppText("${macro.opacity}%", color = AppColors.onSurface) },
            valueRange = 20f..100f,
            onValueChange = { onChange(macro.copy(opacity = it.roundToInt())) },
            insideMargin = PaddingValues(),
        )
    }
}

/**
 * 分类数量与面板宽度解耦，末项进入新增分类状态。
 * @param items 可选分类，首项表示全部或未分类
 * @param selected 当前分类
 * @param onSelect 切换分类
 * @param onAdd 新增并选中分类
 */
@Composable
private fun MacroGroupPicker(items: List<String>, selected: Int, onSelect: (Int) -> Unit, onAdd: () -> Unit) {
    AppText(stringResource(R.string.impl_record_window_group), level = AppTextLevel.SECONDARY)
    MacroFilters(items, selected, onSelect, onAdd)
}

/** 计时区、三个操作按钮及两侧的触摸留白。 */
val RecordingBarWidth = 84.dp + SizeIconButton * 3 + SpaceHorizontalSmall * 2 + SpaceDivider

/**
 * 录制条的定宽计时区与操作按钮。
 * @param seconds 已录制秒数
 * @param onCancel 取消
 * @param onRestart 清空录制
 * @param onSave 进入命名
 */
@Composable
fun RecordingBar(seconds: Int, onCancel: () -> Unit, onRestart: () -> Unit, onSave: () -> Unit) {
    val recordingLabel = stringResource(R.string.impl_record_window_recording)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.width(84.dp),
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(8.dp).background(AppColors.error, ShapeCircle)
                    .semantics { contentDescription = recordingLabel },
            )
            AppText(
                text = "%02d:%02d".format(seconds / 60, seconds % 60),
                level = AppTextLevel.SECONDARY,
                fontWeight = FontWeight.Medium,
                color = AppColors.onSurface,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(SpaceDivider).height(SizeIconAction).background(AppColors.outline))
        AppFloatingAction(CoreRes.drawable.ic_tabler_x, stringResource(R.string.impl_record_window_cancel), onClick = onCancel)
        AppFloatingAction(CoreRes.drawable.ic_tabler_arrow_back_up, stringResource(R.string.impl_record_window_restart), onClick = onRestart)
        AppFloatingAction(
            CoreRes.drawable.ic_tabler_check,
            stringResource(R.string.impl_record_window_save),
            tint = AppColors.primary,
            onClick = onSave,
        )
    }

}

/**
 * 录制完成后的命名面板。选择分类与新建分类共用同一组稳定标识。
 * @param suggestedName 默认名称
 * @param categories 分类标识与名称，首项为未分类
 * @param onAdd 新增分类并返回标识
 * @param onCancel 放弃录制
 * @param onSave 保存名称和分类标识
 * @param modifier 窗口边界
 * @param drag 标题拖动手势
 */
@Composable
fun MacroSavePanel(
    suggestedName: String,
    categories: List<Pair<String, String>>,
    onAdd: (String) -> String,
    onCancel: () -> Unit,
    onSave: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    drag: Modifier = Modifier,
) {
    var name by rememberSaveable(suggestedName) { mutableStateOf(suggestedName) }
    var selected by rememberSaveable { mutableStateOf(categories.first().first) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var group by rememberSaveable { mutableStateOf("") }
    val labels = categories.map { it.second }
    val index = categories.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val cancel = { if (adding) adding = false else onCancel() }
    AppFloatingPanel(
        title = stringResource(if (adding) R.string.impl_record_window_add_group else R.string.impl_record_window_naming),
        icon = WorkspaceMode.RECORD.iconResId,
        collapseLabel = "",
        onCollapse = null,
        onClose = cancel,
        headerModifier = drag,
        contentKey = adding,
        modifier = modifier,
    ) {
        if (!adding) {
            MacroFilters(labels, index, { selected = categories[it].first }) {
                group = ""
                adding = true
            }
        }
        MacroNaming(
            if (adding) group else name,
            { if (adding) group = it else name = it },
            adding, labels, cancel,
        ) {
            if (adding) {
                selected = onAdd(it)
                adding = false
            } else {
                onSave(it, categories[index].first)
            }
        }
    }
}

/**
 * 独立快捷键的状态文案，实际按键与示例由各自宿主处理拖动和点击。
 * @param label 宏名
 * @param playing 是否正在回放
 * @param scale 按键与文字共用的尺寸倍率
 */
@Composable
internal fun MacroKeyLabel(label: String, playing: Boolean, scale: Float) {
    val style = AppTextStyles.body2
    AppText(
        if (playing) stringResource(R.string.impl_record_window_stop) else label,
        style = style.copy(fontSize = style.fontSize * scale),
        color = if (playing) AppColors.error else AppColors.onSurface,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 回放设置的窄窗预览，核对开关、三个步进器和底部操作的布局。 */
@ComponentPreviewLightAndDark
@Composable
private fun PlaybackPanelPreview() {
    AppTheme {
        AppFloatingHost {
            AppFloatingPanel(
                stringResource(R.string.impl_record_window_detail), WorkspaceMode.RECORD.iconResId,
                stringResource(R.string.impl_record_window_collapse), {}, Modifier.width(300.dp).background(floatingSurfaceColor()),
                onClose = {},
            ) {
                MacroEditor(MacroFields("签到", 0), 1, {}, listOf("未分类"), {}, {}, {}, {})
            }
        }
    }
}

/** 有限高度下的命名表单预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun SavePanelPreview() {
    AppTheme {
        AppFloatingHost {
            MacroSavePanel(
                "签到", listOf("0" to "未分类", "1" to "工作"), { "1" }, {}, { _, _ -> },
                Modifier.width(300.dp).heightIn(max = 260.dp).background(floatingSurfaceColor()),
            )
        }
    }
}
