package com.joker.defthand.feature.record.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent
import io.github.suqi8.coui.kmp.basic.Slider
import io.github.suqi8.coui.kmp.basic.Switch
import io.github.suqi8.coui.kmp.squircle.squircleBorder
import io.github.suqi8.coui.kmp.squircle.squircleClip
import io.github.suqi8.coui.kmp.squircle.squircleSurface
import com.joker.defthand.feature.record.api.component.RecordChip
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.record.api.R as RecordRes
/**
 * 悬浮窗开关（委托给 Miuix Switch）。
 *
 * @param checked 是否开启
 * @param onCheckedChange 开关回调
 * @param modifier 修饰符
 */
@Composable
fun RecordSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier)
}

/**
 * 悬浮窗滑块（委托给 Miuix Slider）。
 *
 * @param value 当前值
 * @param range 取值范围
 * @param onValueChange 值变化回调
 * @param modifier 修饰符
 */
@Composable
fun RecordSlider(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = value.toFloat(),
        valueRange = range.first.toFloat()..range.last.toFloat(),
        onValueChange = { onValueChange(it.toInt()) },
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * 悬浮窗顶部导航栏。
 *
 * 左侧为强调色圆点加应用名称，右侧为收起与关闭按钮，整栏作为拖动把手。
 *
 * @param brand 应用名称
 * @param brandSuffix 名称后缀
 * @param minimalIcon 收起按钮图标
 * @param closeIcon 关闭按钮图标
 * @param dragModifier 拖动把手修饰符
 * @param onMinimize 收起回调
 * @param onExit 关闭回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordHeader(
    brand: String,
    brandSuffix: String,
    minimalIcon: Painter,
    closeIcon: Painter,
    dragModifier: Modifier,
    onMinimize: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = windowAccent()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(WindowPalette.surfaceDeep)
            .then(dragModifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .squircleClip(cornerRadius = 6.dp)
                .clickable(onClick = onMinimize),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    // 整圆由运行时尺寸决定半径，平滑圆角仅作用于圆角矩形，保留圆弧。
                    .clip(CircleShape)
                    .background(accent),
            )
            Spacer(modifier = Modifier.width(10.dp))
            AppText(
                text = brand,
                color = WindowPalette.onSurface,
                style = AppTextStyles.body1.copy(fontSize = 12.sp, letterSpacing = 1.sp),
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(modifier = Modifier.width(4.dp))
            AppText(
                text = brandSuffix,
                color = accent,
                style = AppTextStyles.body1.copy(fontSize = 12.sp, letterSpacing = 1.sp),
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CommonIcon(
                painter = minimalIcon,
                contentDescription = stringResource(RecordRes.string.record_overlay_collapse),
                size = 16.dp,
                tint = WindowPalette.onSurfaceSecondary,
                modifier = Modifier
                    .squircleClip(cornerRadius = 4.dp)
                    .clickable(onClick = onMinimize),
            )
            CommonIcon(
                painter = closeIcon,
                contentDescription = stringResource(RecordRes.string.record_overlay_close),
                size = 16.dp,
                tint = WindowPalette.onSurfaceSecondary,
                modifier = Modifier
                    .squircleClip(cornerRadius = 4.dp)
                    .clickable(onClick = onExit),
            )
        }
    }
}

/**
 * 悬浮窗分段选择器。
 *
 * 两种形态：
 * 1. 分段控件（默认）——整行深色底，选中项为强调色实心块，用于右侧分栏页签；
 * 2. 纯按钮（[plain]）——无深色底，只有文字与选中态填充块，用于分类选择。
 *
 * 选项较多时传入 [scrollable] 横向滚动；[compact] 再缩小一档用于分类。
 *
 * @param options 选项列表
 * @param selectedOption 当前选中项
 * @param onOptionSelect 选择回调
 * @param modifier 修饰符
 * @param scrollable 选项较多时横向滚动
 * @param compact 是否使用更紧凑的一档尺寸
 * @param plain 是否去掉深色底只保留纯按钮
 * @author Joker.X
 */
@Composable
fun RecordSegment(
    options: List<String>,
    selectedOption: String,
    onOptionSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    compact: Boolean = false,
    plain: Boolean = false,
) {
    val accent = windowAccent()
    val optionHeight = if (compact) 22.dp else 26.dp
    val optionFontSize = if (compact) 9.sp else 10.sp
    val optionMinWidth = if (compact) 36.dp else 46.dp
    val optionPadding = if (compact) 7.dp else 8.dp
    val optionRadius = if (compact) 4.dp else 5.dp
    val containerRadius = if (compact) 6.dp else 7.dp
    val containerPadding = if (plain) 0.dp else 2.dp

    Row(
        modifier = modifier
            // 可滚动时按内容宽度排布，避免单个选项被拉伸占满整行
            .then(if (scrollable) Modifier.wrapContentWidth() else Modifier.fillMaxWidth())
            .then(
                if (plain) {
                    Modifier
                } else {
                    Modifier.squircleSurface(
                        color = WindowPalette.surfaceDeep,
                        cornerRadius = containerRadius,
                    )
                },
            )
            .padding(containerPadding)
            .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement = if (plain) Arrangement.spacedBy(4.dp) else Arrangement.Start,
    ) {
        options.forEach { option ->
            val selected = option == selectedOption
            Box(
                modifier = Modifier
                    .then(if (scrollable) Modifier.widthIn(min = optionMinWidth) else Modifier.weight(1f))
                    .height(optionHeight)
                    .squircleSurface(
                        color = if (selected) accent else Color.Transparent,
                        cornerRadius = optionRadius,
                    )
                    .clickable { onOptionSelect(option) }
                    .padding(horizontal = optionPadding),
                contentAlignment = Alignment.Center,
            ) {
                AppText(
                    text = option,
                    color = if (selected) Color.White else WindowPalette.onSurfaceSecondary,
                    style = AppTextStyles.body1.copy(fontSize = optionFontSize),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 悬浮窗侧边栏文本项。
 *
 * 与参考实现侧边目录一致：选中时左侧显示强调色竖条并高亮背景，文字转为白色。
 *
 * @param label 显示文案
 * @param active 是否选中
 * @param enabled 对应宏是否启用，未启用时文字变淡
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordSideRow(
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = windowAccent()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 10.dp)
            .squircleSurface(
                color = if (active) accent.copy(alpha = 0.15f) else Color.Transparent,
                cornerRadius = 8.dp,
            )
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(20.dp)
                // 整圆由运行时尺寸决定半径，平滑圆角仅作用于圆角矩形，保留圆弧。
                .clip(CircleShape)
                .background(if (active) accent else Color.Transparent),
        )
        Spacer(modifier = Modifier.width(12.dp))
        AppText(
            text = label,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.35f)
                active -> WindowPalette.onSurface
                else -> WindowPalette.onSurfaceSecondary
            },
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 悬浮窗侧边栏底部操作项。
 *
 * 与参考实现底部「退出脚本」一致：图标加文案的一整行。
 *
 * @param label 文案
 * @param icon 图标
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordSideActionRow(
    label: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 10.dp)
            .squircleClip(cornerRadius = 8.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(modifier = Modifier.width(14.dp))
        CommonIcon(
            painter = icon,
            contentDescription = null,
            size = 15.dp,
            tint = WindowPalette.onSurfaceSecondary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        AppText(
            text = label,
            color = WindowPalette.onSurfaceSecondary,
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 悬浮窗数字进步器。
 *
 * 与参考实现的数值调整一致：左右按钮加减，中间数字可点击直接输入；
 * 数字输入时需要悬浮窗可获焦，因此把焦点变化回调交给调用方切换窗口焦点。
 *
 * @param value 当前值
 * @param onValueChange 值变化回调
 * @param onFocusChanged 输入框焦点变化回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordNumberStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf(TextFieldValue(value.toString())) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Row(
        modifier = modifier
            .squircleClip(cornerRadius = 8.dp)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        StepperButton(painter = painterResource(CoreRes.drawable.ic_tabler_chevron_left)) {
            onValueChange(value - 1)
        }
        Box(
            modifier = Modifier
                .widthIn(min = 48.dp)
                .height(32.dp)
                .clickable {
                    editing = true
                    val text = value.toString()
                    input = TextFieldValue(text = text, selection = TextRange(0, text.length))
                },
            contentAlignment = Alignment.Center,
        ) {
            if (editing) {
                LaunchedEffect(Unit) {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            input.text.toIntOrNull()?.let(onValueChange)
                            editing = false
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        },
                    ),
                    textStyle = TextStyle(
                        color = WindowPalette.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(windowAccent()),
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        .padding(horizontal = 4.dp)
                        .onFocusChanged { onFocusChanged(it.isFocused) },
                )
            } else {
                AppText(
                    text = value.toString(),
                    color = WindowPalette.onSurface,
                    style = AppTextStyles.body1.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
        StepperButton(painter = painterResource(CoreRes.drawable.ic_tabler_chevron_right)) {
            onValueChange(value + 1)
        }
    }
}

/**
 * 进步器加减按钮。
 *
 * 长按连续加减，与参考实现一致。
 *
 * @param painter 按钮图标
 * @param onStep 单步回调
 * @author Joker.X
 */
@Composable
private fun StepperButton(painter: Painter, onStep: () -> Unit) {
    val currentOnStep by rememberUpdatedState(onStep)
    var pressed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (pressed) {
            currentOnStep()
            kotlinx.coroutines.delay(400)
            while (true) {
                currentOnStep()
                kotlinx.coroutines.delay(80)
            }
        }
    }
    Box(
        modifier = Modifier
            .size(28.dp)
            .squircleSurface(
                color = if (pressed) windowAccent().copy(alpha = 0.2f) else WindowPalette.stepperButton,
                cornerRadius = 6.dp,
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitFirstDown()
                        pressed = true
                        waitForUpOrCancellation()
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        CommonIcon(
            painter = painter,
            contentDescription = null,
            size = 16.dp,
            tint = if (pressed) windowAccent() else WindowPalette.onSurfaceSecondary,
        )
    }
}
/**
 * 悬浮窗开关行。
 *
 * @param title 设置项名称
 * @param subtitle 设置项说明
 * @param checked 是否开启
 * @param onCheckedChange 开关回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AppText(
                text = title,
                color = WindowPalette.onSurface,
                style = AppTextStyles.body1.copy(fontSize = 14.sp),
                fontWeight = FontWeight.Medium,
            )
            if (subtitle.isNotEmpty()) {
                AppText(
                    text = subtitle,
                    color = WindowPalette.onSurfaceSecondary,
                    style = AppTextStyles.body1.copy(fontSize = 11.sp),
                )
            }
        }
        Spacer(modifier = Modifier.width(SpaceHorizontalSmall))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * 悬浮窗滑块行。
 *
 * @param label 设置项名称
 * @param value 当前值
 * @param range 取值范围
 * @param valueText 数值展示文本
 * @param onValueChange 值变化回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    valueText: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = windowAccent()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppText(
                text = label,
                color = WindowPalette.onSurface,
                style = AppTextStyles.body1.copy(fontSize = 13.sp),
                fontWeight = FontWeight.Medium,
            )
            AppText(
                text = valueText,
                color = accent,
                style = AppTextStyles.body1.copy(fontSize = 12.sp),
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = value.toFloat(),
            valueRange = range.first.toFloat()..range.last.toFloat(),
            onValueChange = { onValueChange(it.toInt()) }
        )
    }
}
/**
 * 悬浮窗深色输入框。
 *
 * @param value 当前文本
 * @param onValueChange 文本变化回调
 * @param onFocusChanged 焦点变化回调
 * @param modifier 修饰符
 * @param focusRequesterModifier 焦点请求修饰符
 * @param textSizeSp 文字字号
 * @author Joker.X
 */
@Composable
fun RecordDarkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    focusRequesterModifier: Modifier = Modifier,
    textSizeSp: Float = 13f,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .squircleSurface(
                color = Color.White.copy(alpha = 0.05f),
                cornerRadius = 8.dp,
            )
            .squircleBorder(
                width = 1.dp,
                color = WindowPalette.border,
                cornerRadius = 8.dp,
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = WindowPalette.onSurface, fontSize = textSizeSp.sp),
            cursorBrush = SolidColor(windowAccent()),
            modifier = Modifier
                .fillMaxWidth()
                .then(focusRequesterModifier)
                .onFocusChanged { onFocusChanged(it.isFocused) },
        )
    }
}

/**
 * 悬浮窗字段标签。
 *
 * @param label 标签文案
 * @author Joker.X
 */
@Composable
fun RecordFieldLabel(label: String) {
    AppText(
        text = label,
        color = WindowPalette.onSurfaceSecondary,
        style = AppTextStyles.body1.copy(fontSize = 11.sp),
        maxLines = 1,
        softWrap = false,
    )
}

/**
 * 悬浮窗描边按钮。
 *
 * @param label 按钮文案
 * @param contentColor 文字颜色
 * @param borderColor 描边颜色
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordOutlineButton(
    label: String,
    contentColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .squircleClip(cornerRadius = 10.dp)
            .squircleBorder(
                width = 1.dp,
                color = borderColor,
                cornerRadius = 10.dp,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = label,
            color = contentColor,
            style = AppTextStyles.body1.copy(fontSize = 14.sp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 悬浮窗操作按钮。
 *
 * @param label 按钮文案
 * @param containerColor 背景色
 * @param contentColor 内容色
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param iconRes 图标资源 ID，为空时只展示文案
 * @param height 按钮高度
 * @author Joker.X
 */
@Composable
fun RecordActionButton(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    height: androidx.compose.ui.unit.Dp = 34.dp,
) {
    Row(
        modifier = modifier
            .height(height)
            .squircleSurface(
                color = containerColor,
                cornerRadius = 8.dp,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = SpaceHorizontalMedium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (iconRes != null) {
            CommonIcon(resId = iconRes, contentDescription = null, size = 16.dp, tint = contentColor)
            Spacer(modifier = Modifier.width(SpaceHorizontalXSmall))
        }
        AppText(
            text = label,
            color = contentColor,
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 悬浮窗内容卡片。
 *
 * @param modifier 修饰符
 * @param contentPadding 内边距
 * @param content 内容
 * @author Joker.X
 */
@Composable
fun RecordOverlayCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .squircleSurface(
                color = WindowPalette.card,
                cornerRadius = 12.dp,
            )
            .squircleBorder(
                width = 1.dp,
                color = WindowPalette.border,
                cornerRadius = 12.dp,
            )
            .padding(contentPadding),
    ) {
        content()
    }
}

/**
 * 悬浮窗组件预览容器。
 *
 * 悬浮窗固定为深色外观，统一在深色主题与面板底色下预览，便于对比组件观感与间距。
 *
 * @param content 预览内容
 * @author Joker.X
 */
@Composable
private fun RecordComponentPreview(content: @Composable ColumnScope.() -> Unit) {
    AppTheme(darkTheme = true) {
        Column(
            modifier = Modifier
                .background(WindowPalette.surface)
                .padding(SpaceHorizontalMedium),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            content()
        }
    }
}

/**
 * 悬浮窗顶部栏深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RecordHeaderPreviewDark() {
    RecordComponentPreview {
        RecordHeader(
            brand = stringResource(RecordRes.string.record_overlay_brand),
            brandSuffix = stringResource(RecordRes.string.record_overlay_brand_suffix),
            minimalIcon = painterResource(RecordRes.drawable.ic_tabler_minus),
            closeIcon = painterResource(CoreRes.drawable.ic_tabler_x),
            dragModifier = Modifier,
            onMinimize = {},
            onExit = {},
        )
    }
}

/**
 * 悬浮窗导航行深色预览：分栏页签与左栏行。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RecordSideControlsPreviewDark() {
    RecordComponentPreview {
        RecordSegment(
            options = listOf("信息", "回放", "外观"),
            selectedOption = "信息",
            onOptionSelect = {},
        )
        RecordSideRow(label = "签到领取", active = true, enabled = true, onClick = {})
        RecordSideRow(label = "每日任务", active = false, enabled = false, onClick = {})
        RecordSideActionRow(label = "新建宏", icon = painterResource(CoreRes.drawable.ic_tabler_plus), onClick = {})
    }
}

/**
 * 悬浮窗表单控件深色预览：标签、输入框、开关、滑块与步进器。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RecordFormControlsPreviewDark() {
    RecordComponentPreview {
        RecordFieldLabel(label = stringResource(RecordRes.string.record_field_name))
        RecordDarkTextField(value = "签到领取", onValueChange = {}, onFocusChanged = {})
        RecordSwitchRow(
            title = "启用",
            subtitle = "启用后显示悬浮按键",
            checked = true,
            onCheckedChange = {},
        )
        Switch(checked = false, onCheckedChange = {})
        RecordSliderRow(
            label = "执行速度",
            value = 2,
            range = 1..5,
            valueText = "2x",
            onValueChange = {},
        )
        RecordNumberStepper(value = 3, onValueChange = {}, onFocusChanged = {})
    }
}

/**
 * 悬浮窗操作控件深色预览：实心按钮、描边按钮、标签片与卡片。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RecordActionControlsPreviewDark() {
    RecordComponentPreview {
        RecordActionButton(
            label = stringResource(RecordRes.string.record_bar_save),
            containerColor = AppColors.primary,
            contentColor = Color.White,
            onClick = {},
        )
        RecordOutlineButton(
            label = stringResource(RecordRes.string.record_bar_cancel),
            contentColor = WindowPalette.onSurface,
            borderColor = WindowPalette.border,
            onClick = {},
        )
        RecordChip(label = "游戏", selected = true, onClick = {})
        RecordOverlayCard {
            RecordFieldLabel(label = stringResource(RecordRes.string.record_field_category))
        }
    }
}
