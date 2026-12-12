package com.joker.defthand.feature.record.impl.service

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.automation.input.PrivilegedTouchSource
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.core.service.BaseService
import com.joker.defthand.core.service.startForegroundServiceNotification
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.WindowBoundsRegistry
import com.joker.defthand.core.service.window.WindowLifecycleOwner
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import com.joker.defthand.feature.record.impl.component.RecordActionButton
import com.joker.defthand.feature.record.impl.component.RecordDarkTextField
import com.joker.defthand.feature.record.impl.component.RecordFieldLabel
import com.joker.defthand.feature.record.impl.component.RecordRecordingBarWindow
import com.joker.defthand.feature.record.impl.component.RecordSegment
import com.joker.defthand.feature.record.api.state.RecordMacroState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import io.github.suqi8.coui.kmp.squircle.squircleBorder
import io.github.suqi8.coui.kmp.squircle.squircleSurface

/** 录制条位置持久化标识。 */
private const val BAR_POSITION_KEY = "record_recording_bar"

/** 录制条在自家悬浮窗区域中的标识，录制时据此排除自家窗口上的触摸。 */
private const val BAR_OVERLAY_KEY = "record_capture_bar"

/** 录制条默认位置相对屏幕左上角的偏移。 */
private const val BAR_DEFAULT_X = 24
private const val BAR_DEFAULT_Y = 130

/**
 * 录制采集服务。
 *
 * 录制不再铺全屏采集层：通过特权通道旁路读取内核触摸设备获得真实触摸采样，
 * 目标应用直接收到原生触摸，因此操作零延迟、天然穿透，也不会出现覆盖层带来的坐标偏移。
 *
 * 服务只管理录制条窗口：录制中显示时长与取消、重录、保存，点保存后原地切换为保存面板，可拖动。
 *
 * @author Joker.X
 */
class RecordCaptureService : BaseService() {

    private val lifecycleOwner = WindowLifecycleOwner()

    private val mainHandler = Handler(Looper.getMainLooper())

    private var barView: ComposeView? = null

    private var barParams: WindowManager.LayoutParams? = null

    private val touchSource = PrivilegedTouchSource()

    /** 触摸采集是否已启动，避免重复订阅内核设备。 */
    private var capturing = false

    private val gestureRecorder = RecordGestureRecorder(
        isIgnoredStart = { x, y -> WindowBoundsRegistry.contains(x, y) },
        onLivePath = { points -> mainHandler.post { RecordTrackOverlay.showLivePath(points, nextStepIndex()) } },
        onGesture = { points, startMillis, endMillis ->
            mainHandler.post { finishGesture(points, startMillis, endMillis) }
        },
    )

    /**
     * 切换录制条窗口的可获焦状态。
     *
     * 保存面板的名称输入框需要输入法，因此仅在保存阶段让窗口可获焦。
     *
     * @param focusable 是否可获焦
     * @author Joker.X
     */
    private fun setBarFocusable(focusable: Boolean) {
        val view = barView ?: return
        val params = barParams ?: return
        params.flags = if (focusable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { windowManager().updateViewLayout(view, params) }
    }

    /**
     * 移动录制条到新位置并持久化。
     *
     * @param dx 横向位移
     * @param dy 纵向位移
     * @author Joker.X
     */
    private fun moveBarBy(dx: Float, dy: Float) {
        val view = barView ?: return
        val params = barParams ?: return
        val margin = (8 * resources.displayMetrics.density).toInt()
        params.x = (params.x + dx.toInt()).coerceIn(
            margin,
            (ScreenMetrics.getScreenWidth() - view.width - margin).coerceAtLeast(margin),
        )
        params.y = (params.y + dy.toInt()).coerceIn(
            margin,
            (ScreenMetrics.getScreenHeight() - view.height - margin).coerceAtLeast(margin),
        )
        runCatching { windowManager().updateViewLayout(view, params) }
        reportBarBounds()
    }

    /**
     * 把录制条收敛回屏幕可视区内。
     *
     * 保存面板比录制条更高，拖到屏幕边缘后内容可能超出屏幕，因此在尺寸变化后统一收敛。
     *
     * @author Joker.X
     */
    private fun clampBarIntoScreen() {
        val view = barView ?: return
        val params = barParams ?: return
        if (view.width <= 0 || view.height <= 0) return
        val margin = (8 * resources.displayMetrics.density).toInt()
        val x = params.x.coerceIn(
            margin,
            (ScreenMetrics.getScreenWidth() - view.width - margin).coerceAtLeast(margin),
        )
        val y = params.y.coerceIn(
            margin,
            (ScreenMetrics.getScreenHeight() - view.height - margin).coerceAtLeast(margin),
        )
        if (x == params.x && y == params.y) return
        params.x = x
        params.y = y
        runCatching { windowManager().updateViewLayout(view, params) }
        reportBarBounds()
        persistBarPosition()
    }

    /**
     * 持久化录制条当前位置。
     *
     * @author Joker.X
     */
    private fun persistBarPosition() {
        val params = barParams ?: return
        RuleSettingsState.updateOverlayPosition(BAR_POSITION_KEY, params.x, params.y)
    }

    /**
     * 取当前录制即将记录的操作序号。
     *
     * @return 已记录操作数加一
     * @author Joker.X
     */
    private fun nextStepIndex(): Int = (RecordMacroState.recordingFlow.value?.steps?.size ?: 0) + 1

    /**
     * 完成一次手势：识别类型并写入录制，同时提交轨迹标记。
     *
     * @param points 屏幕坐标下的完整路径点
     * @param startMillis 手势开始时间
     * @param endMillis 手势结束时间
     * @author Joker.X
     */
    private fun finishGesture(points: List<Offset>, startMillis: Long, endMillis: Long) {
        val duration = (endMillis - startMillis).coerceAtLeast(1L)
        val step = RecordTouchRecorder.classify(points, duration) ?: return
        AppLogger.d(
            "录制手势 type=${step.type} points=${points.size} duration=$duration",
            "起点=(${points.first().x.toInt()},${points.first().y.toInt()})",
            "终点=(${points.last().x.toInt()},${points.last().y.toInt()})",
        )
        RecordMacroState.addStep(step, startMillis, endMillis)
        RecordTrackOverlay.commitPath(points, RecordMacroState.recordingFlow.value?.steps?.size ?: 1)
    }

    /**
     * 启动触摸采集。
     *
     * 录制依赖特权服务旁路读取内核触摸设备，未连接时提示用户先连接 Root 或 Shizuku，
     * 并立即结束本次录制，避免出现「看似在录、实际什么都没记」的假象。
     *
     * @author Joker.X
     */
    private fun startTouchCapture() {
        if (capturing) return
        capturing = true
        serviceScope.launch {
            if (privilegeContextFlow.value == null) {
                capturing = false
                RuleToast.show(getString(RecordRes.string.record_need_privilege))
                RecordMacroState.cancelRecording()
                stopSelf()
                return@launch
            }
            touchSource.start(serviceScope) { samples -> gestureRecorder.feed(samples) }
        }
    }

    /**
     * 停止触摸采集。
     *
     * 进入命名阶段后不再采集，保存面板上的点击因此不会写入录制内容。
     *
     * @author Joker.X
     */
    private fun stopTouchCapture() {
        if (!capturing) return
        capturing = false
        touchSource.stop()
        gestureRecorder.reset()
    }

    /**
     * 按命名状态启停采集。
     *
     * 保存面板弹出期间停止采集并清空轨迹绘制，取消命名后恢复采集；
     * 录制已结束时不再恢复。
     *
     * @author Joker.X
     */
    private fun observeNaming() {
        serviceScope.launch {
            RecordMacroState.namingFlow.collect { naming ->
                if (naming != null) {
                    stopTouchCapture()
                    RecordTrackOverlay.clear()
                } else if (RecordMacroState.recordingFlow.value != null) {
                    startTouchCapture()
                }
            }
        }
    }

    /**
     * 上报录制条显示区域。
     *
     * 录制条与保存面板同属本应用界面，录制时据该区域丢弃落在其上的触摸，
     * 避免点「取消/重录/保存」被记录成操作步骤。
     *
     * @author Joker.X
     */
    private fun reportBarBounds() {
        val view = barView ?: return
        if (view.width <= 0 || view.height <= 0) return
        val location = IntArray(2)
        runCatching { view.getLocationOnScreen(location) }
        WindowBoundsRegistry.update(
            BAR_OVERLAY_KEY,
            Rect(location[0], location[1], location[0] + view.width, location[1] + view.height),
        )
    }

    /**
     * 录制条内容。
     *
     * 录制中显示录制条，保存阶段原地切换为保存面板；整块可拖动。
     *
     * @param onDrag 拖动回调
     * @param onDragEnd 拖动结束回调
     * @author Joker.X
     */
    @Composable
    private fun RecordBarContent(onDrag: (Offset) -> Unit, onDragEnd: () -> Unit) {
        val naming by RecordMacroState.namingFlow.collectAsState()
        Box(
            modifier = Modifier.pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                ) { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount)
                }
            },
        ) {
            if (naming == null) {
                RecordRecordingBarWindow(
                    onCancel = { RecordMacroState.cancelRecording() },
                    onRestart = {
                        // 重录丢弃已画轨迹，避免旧标记与新录制内容混在一起
                        RecordTrackOverlay.clear()
                        RecordMacroState.restartRecording()
                    },
                    onSave = {
                        RecordMacroState.requestSave(
                            getString(
                                RecordRes.string.record_default_macro_name,
                                RecordMacroState.nextMacroIndex(),
                            ),
                        )
                    },
                )
            } else {
                RecordSavePanel(onRequestFocus = { setBarFocusable(it) })
            }
        }
    }

    /**
     * 保存面板。
     *
     * 与悬浮窗同一套深色风格：标题、分类选择（紧凑纯按钮 + 新建）、名称输入、取消与确定。
     *
     * @param onRequestFocus 名称输入框焦点变化回调
     * @author Joker.X
     */
    @Composable
    private fun RecordSavePanel(onRequestFocus: (Boolean) -> Unit) {
        val naming by RecordMacroState.namingFlow.collectAsState()
        val request = naming ?: return
        val categories by RecordMacroState.categoriesFlow.collectAsState()
        val accent = windowAccent()
        val allLabel = stringResource(RecordRes.string.record_category_all)
        var name by remember(request.suggestedName) { mutableStateOf(request.suggestedName) }
        var selectedCategoryId by remember { mutableStateOf(RecordMacroState.ALL_CATEGORY_ID) }
        var creatingCategory by remember { mutableStateOf(false) }
        var newCategoryName by remember { mutableStateOf("") }
        val nameFocusRequester = remember { FocusRequester() }

        // 保存面板要让窗口可获焦，否则输入框拿不到焦点、输入法不弹出
        LaunchedEffect(Unit) {
            setBarFocusable(true)
            runCatching { nameFocusRequester.requestFocus() }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .squircleSurface(
                    color = WindowPalette.surface,
                    cornerRadius = 12.dp,
                )
                .squircleBorder(
                    width = 1.dp,
                    color = WindowPalette.border,
                    cornerRadius = 12.dp,
                )
                .padding(12.dp),
        ) {
            AppText(
                text = stringResource(RecordRes.string.record_naming_title),
                color = WindowPalette.onSurface,
                style = AppTextStyles.body1.copy(fontSize = 13.sp),
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(10.dp))
            RecordFieldLabel(stringResource(RecordRes.string.record_field_category))
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    RecordSegment(
                        options = listOf(allLabel) + categories.map { it.name },
                        selectedOption = if (selectedCategoryId == RecordMacroState.ALL_CATEGORY_ID) {
                            allLabel
                        } else {
                            categories.firstOrNull { it.id == selectedCategoryId }?.name ?: allLabel
                        },
                        onOptionSelect = { label ->
                            selectedCategoryId = if (label == allLabel) {
                                RecordMacroState.ALL_CATEGORY_ID
                            } else {
                                categories.firstOrNull { it.name == label }?.id
                                    ?: RecordMacroState.ALL_CATEGORY_ID
                            }
                        },
                        scrollable = true,
                        compact = true,
                        plain = true,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                RecordActionButton(
                    label = stringResource(RecordRes.string.record_category_new),
                    containerColor = WindowPalette.card,
                    contentColor = WindowPalette.onSurface,
                    onClick = { creatingCategory = !creatingCategory },
                )
            }
            if (creatingCategory) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RecordDarkTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        onFocusChanged = onRequestFocus,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    RecordActionButton(
                        label = stringResource(RecordRes.string.record_action_confirm),
                        containerColor = accent,
                        contentColor = Color.White,
                        onClick = {
                            val trimmed = newCategoryName.trim()
                            if (trimmed.isNotEmpty()) {
                                selectedCategoryId = RecordMacroState.addCategory(trimmed).id
                                newCategoryName = ""
                                creatingCategory = false
                            }
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            RecordFieldLabel(stringResource(RecordRes.string.record_field_name))
            Spacer(modifier = Modifier.height(4.dp))
            RecordDarkTextField(
                value = name,
                onValueChange = { name = it },
                onFocusChanged = onRequestFocus,
                focusRequesterModifier = Modifier.focusRequester(nameFocusRequester),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RecordActionButton(
                    label = stringResource(RecordRes.string.record_action_cancel),
                    containerColor = WindowPalette.card,
                    contentColor = Color.White,
                    onClick = { RecordMacroState.cancelNaming() },
                    modifier = Modifier.weight(1f),
                )
                RecordActionButton(
                    label = stringResource(RecordRes.string.record_action_confirm),
                    containerColor = accent,
                    contentColor = Color.White,
                    onClick = { RecordMacroState.confirmNaming(name.trim(), selectedCategoryId) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    /**
     * 创建录制条窗口。
     *
     * @author Joker.X
     */
    private fun attachBarWindow() {
        lifecycleOwner.onCreate()
        val saved = RuleSettingsState.overlayPosition(BAR_POSITION_KEY)
        val density = resources.displayMetrics.density
        val bar = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.START or Gravity.TOP
            x = saved?.getOrNull(0) ?: (BAR_DEFAULT_X * density).toInt()
            y = saved?.getOrNull(1) ?: (BAR_DEFAULT_Y * density).toInt()
        }
        barParams = bar
        val barCompose = ComposeView(this).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                AppTheme {
                    RecordBarContent(
                        onDrag = { moveBarBy(it.x, it.y) },
                        onDragEnd = { persistBarPosition() },
                    )
                }
            }
        }
        runCatching { windowManager().addView(barCompose, bar) }
            .onFailure { AppLogger.d("添加录制条失败", it) }
        barCompose.viewTreeObserver.addOnGlobalLayoutListener {
            reportBarBounds()
            clampBarIntoScreen()
        }
        barView = barCompose
    }

    /**
     * 获取窗口管理器。
     *
     * @return 窗口管理器
     * @author Joker.X
     */
    private fun windowManager(): WindowManager =
        getSystemService(Context.WINDOW_SERVICE) as WindowManager

    init {
        usePresence(isRunning)
        onCreated {
            // 录制期间显示操作轨迹
            RecordTrackOverlay.ensure()
            startForegroundServiceNotification(
                channelId = CHANNEL_ID,
                title = getString(RecordRes.string.record_recording_channel),
                text = getString(RecordRes.string.record_recording_channel_desc),
                notificationId = NOTIFICATION_ID,
            )
            attachBarWindow()
            startTouchCapture()
            observeNaming()
        }
        onDestroyed {
            touchSource.stop()
            capturing = false
            gestureRecorder.reset()
            // 录制条关闭后必须清除区域，否则该位置的真实触摸会被误判为自家界面
            WindowBoundsRegistry.clear(BAR_OVERLAY_KEY)
            RecordTrackOverlay.release()
            mainHandler.removeCallbacksAndMessages(null)
            barView?.let { view -> runCatching { windowManager().removeView(view) } }
            barView = null
            barParams = null
            lifecycleOwner.onDestroy()
        }
    }

    companion object {
        private const val CHANNEL_ID = "record_recording_bar"
        private const val NOTIFICATION_ID = 1022

        private val runningFlow = MutableStateFlow(false)

        /** 录制采集服务是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow
    }
}
