package com.joker.defthand.feature.record.impl.component

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import com.joker.defthand.feature.record.impl.service.RecordWindowFailure
import com.joker.defthand.feature.record.impl.service.handleRecordWindowFailure
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SizeIconButton
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.service.window.WindowBoundsRegistry
import com.joker.defthand.core.service.window.WindowPositionStore
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.ui.component.floating.AppFloatingHost
import com.joker.defthand.core.ui.component.floating.AppFloatingStage
import com.joker.defthand.core.ui.component.floating.FloatingDock
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.record.impl.service.RecordPlayer
import kotlin.math.roundToInt

/**
 * 每个已启用的宏拥有独立的系统窗口和位置，按键之间的空白区域由下层应用接收。
 */
@Composable
fun RecordMacroButtonWindow() {
    val macros by RecordMacroState.macrosFlow.collectAsState()
    val playingMacroId by RecordPlayer.playingMacroIdFlow.collectAsState()
    val panelExpanded by RecordMacroState.panelExpandedFlow.collectAsState()
    val foreground by WindowRuntime.appForegroundFlow.collectAsState()
    val hidden by WindowRuntime.contentHiddenFlow.collectAsState()
    val recording by RecordMacroState.recordingFlow.collectAsState()
    if (recording != null || panelExpanded || foreground || hidden) return
    macros.filter { it.enabled }.forEachIndexed { index, macro ->
        key(macro.id) {
            MacroKeyWindow(macro, macro.id == playingMacroId, index)
        }
    }
}

/**
 * 随组合挂载按键，继承服务生命周期和主题，销毁时同步移除录制排除区域。
 * @param macro 目标宏
 * @param playing 回放状态
 * @param slot 未保存位置时的默认槽位
 */
@Composable
private fun MacroKeyWindow(macro: RecordMacro, playing: Boolean, slot: Int) {
    val host = LocalView.current
    val parent = rememberCompositionContext()
    val latestMacro by rememberUpdatedState(macro)
    val active by rememberUpdatedState(playing)
    val positionKey = "record_macro_button_${macro.id}"
    val configuration = LocalConfiguration.current
    DisposableEffect(host, positionKey, configuration.screenWidthDp, configuration.screenHeightDp) {
        val context = host.context
        val manager = context.getSystemService(WindowManager::class.java)
        val metrics = context.resources.displayMetrics
        val saved = WindowPositionStore.read(positionKey)
        val slotHeight = (metrics.density * 64).roundToInt()
        val rows = (metrics.heightPixels / slotHeight - 3).coerceAtLeast(1)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = saved?.getOrNull(0) ?: (metrics.density * (16 + 192 * (slot / rows))).roundToInt()
            y = saved?.getOrNull(1) ?: (metrics.density * (160 + 64 * (slot % rows))).roundToInt()
        }
        val view = ComposeView(context)
        view.setParentCompositionContext(parent)
        view.setViewTreeLifecycleOwner(host.findViewTreeLifecycleOwner())
        view.setViewTreeSavedStateRegistryOwner(host.findViewTreeSavedStateRegistryOwner())
        // 位置按屏幕像素持久化，旋转和按键尺寸变化时重新约束。
        val move: (Int, Int) -> Unit = { x, y ->
            val left = macroCoordinate(x, metrics.widthPixels, view.width)
            val top = macroCoordinate(y, metrics.heightPixels, view.height)
            if (view.isAttachedToWindow && (params.x != left || params.y != top)) {
                params.x = left
                params.y = top
                runCatching { manager.updateViewLayout(view, params) }
                    .onFailure { AppLogger.d("移动宏快捷键失败", it) }
            }
        }
        val persist = { WindowPositionStore.write(positionKey, params.x, params.y) }
        view.setContent {
            AppFloatingHost {
                RecordMacroKey(
                    latestMacro,
                    active,
                    Modifier.pointerInput(positionKey) {
                        detectDragGestures(onDragEnd = persist, onDragCancel = persist) { change, delta ->
                            change.consume()
                            move(params.x + delta.x.roundToInt(), params.y + delta.y.roundToInt())
                        }
                    },
                )
            }
        }
        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> move(params.x, params.y) }
        val coordinates = IntArray(2)
        val report = ViewTreeObserver.OnPreDrawListener {
            view.getLocationOnScreen(coordinates)
            val (x, y) = coordinates
            WindowBoundsRegistry.update(positionKey, Rect(x, y, x + view.width, y + view.height))
            true
        }
        view.viewTreeObserver.addOnPreDrawListener(report)
        val attached = runCatching { manager.addView(view, params) }
            .onFailure { error ->
                if (error !is RuntimeException) throw error
                handleRecordWindowFailure(RecordWindowFailure.KEY, error, macro.id)
            }.isSuccess
        onDispose {
            view.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(report)
            if (attached) {
                runCatching { manager.removeViewImmediate(view) }
                    .onFailure { AppLogger.d("移除宏快捷键失败", it) }
            }
            view.disposeComposition()
            WindowBoundsRegistry.clear(positionKey)
        }
    }
}

/**
 * 单个宏悬浮按键。
 *
 * 大小与透明度取自该宏的按键外观设置。
 *
 * @param macro 目标宏
 * @param interactive 是否允许通过点击触发回放
 * @param playing 是否正在回放
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun RecordMacroKey(
    macro: RecordMacro,
    playing: Boolean,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    // 通知关闭时系统可能屏蔽后台 Toast，按键同步显示缺失能力。
    var hint by remember(macro.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(hint) {
        if (hint != null) {
            delay(3_500L)
            hint = null
        }
    }
    MacroShortcut(
        hint?.let { stringResource(it) } ?: macro.name, playing,
        onClick = {
            hint = null
            RecordPlayer.play(macro) { reason ->
                hint = if (reason == RecordRes.string.record_text_channel_required) {
                    RecordRes.string.record_key_accessibility
                } else {
                    RecordRes.string.record_key_permissions
                }
            }
        },
        modifier = modifier, systemWindow = true, interactive = interactive,
        scale = macro.appearance.size / 100f, opacity = macro.appearance.alpha / 100f,
    )
}

/**
 * 可独立定位的宏快捷键。
 * @param label 宏名称
 * @param playing 回放状态
 * @param onClick 开始或停止回放
 * @param modifier 窗口手势或舞台边界
 * @param initialPosition 舞台内的初始相对位置
 * @param systemWindow 是否由独立系统窗口定位
 * @param interactive 是否允许回放
 * @param scale 按键尺寸倍率
 * @param opacity 按键透明度
 */
@Composable
fun MacroShortcut(
    label: String,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialPosition: Offset = Offset.Zero,
    systemWindow: Boolean = false,
    interactive: Boolean = true,
    scale: Float = 1f,
    opacity: Float = 1f,
) {
    val click = if (systemWindow && interactive) Modifier.clickable(onClick = onClick) else Modifier
    AppFloatingStage(
        expanded = false, onExpand = onClick, modifier = modifier.alpha(opacity),
        systemCompactGesture = click,
        dock = FloatingDock.Free, initialPosition = initialPosition, systemWindow = systemWindow,
        compactWidth = 96.dp * scale, compactHeight = SizeIconButton * scale,
        compact = { MacroKeyLabel(label, playing, scale) },
    ) {}
}

/**
 * 宏按键预览。
 *
 * 渲染单个按键，不读取进程级宏状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RecordMacroKeyPreview() {
    AppTheme {
        RecordMacroKey(
            macro = RecordMacro(
                id = "1",
                name = stringResource(RecordRes.string.record_preview_macro_name),
                categoryId = RecordMacroState.ALL_CATEGORY_ID,
                enabled = true,
            ),
            playing = true,
        )
    }
}

/**
 * 将按键限制在可见区内，保留松手位置。窗口大于屏幕时从起点显示。
 * @param coordinate 期望位置
 * @param extent 屏幕轴长
 * @param size 按键轴长
 * @return 可见范围内的起始坐标
 */
internal fun macroCoordinate(coordinate: Int, extent: Int, size: Int): Int =
    coordinate.coerceIn(0, (extent - size).coerceAtLeast(0))
