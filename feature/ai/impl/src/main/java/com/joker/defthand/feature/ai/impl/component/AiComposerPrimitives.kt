package com.joker.defthand.feature.ai.impl.component

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.ui.component.menu.AppPopupPosition
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugTrace

/** 行尾动作按钮尺寸，与 ComposerIconButton 的点击区域一致。 */
internal val ComposerActionButtonSize = 40.dp

/**
 * 输入胶囊内的圆形图标按钮。
 *
 * 不启用材质效果：底色为不透明实色填充，没有半透明滤镜、没有投影，按压只回系统默认涟漪；
 * 主题色实底的发送与停止由动作槽直接使用 [ComposerButtonSurface]。
 *
 * @param painter 图标
 * @param contentDescription 内容描述
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ComposerIconButton(
    painter: Painter,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ComposerButtonSurface(
        onClick = onClick,
        enabled = true,
        onLongClick = null,
        // 与动作槽的语音、停止录音同色：次级容器实色底 + 主文字色图标。
        container = AppColors.secondaryContainer,
        modifier = modifier,
    ) {
        CommonIcon(painter = painter, contentDescription = contentDescription, tint = AppColors.onSurface)
    }
}

/**
 * 输入胶囊内的普通按钮容器。
 *
 * 不使用材质效果：底色由调用方给出并直接填充，颜色不透明，没有半透明滤镜与投影；
 * 按压反馈只回系统默认涟漪（[LocalIndication]），涟漪裁剪在圆角内。
 * 高度固定为 [ComposerActionButtonSize]，宽度由内容撑开且不小于高度：等宽时是圆形按钮，
 * 内容更宽时圆角按高度取半，自动呈软胶囊形态。
 *
 * @param onClick 点击回调
 * @param enabled 是否可点击
 * @param onLongClick 长按回调，为空时只响应点击
 * @param container 按钮底色，[Color.Unspecified] 表示不铺底色
 * @param modifier 修饰符
 * @param content 按钮内容
 * @author Joker.X
 */
@Composable
internal fun ComposerButtonSurface(
    onClick: () -> Unit,
    enabled: Boolean,
    onLongClick: (() -> Unit)?,
    container: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val radius = ComposerActionButtonSize / 2
    Box(
        modifier = modifier
            .height(ComposerActionButtonSize)
            .widthIn(min = ComposerActionButtonSize)
            // 圆角先裁剪，底色与涟漪都落在同一块圆角范围内。
            .clip(RoundedCornerShape(radius))
            .then(
                if (container != Color.Unspecified) Modifier.background(container) else Modifier,
            )
            .then(
                if (enabled) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * 向上箭头图标，用于发送。
 *
 * @param tint 颜色
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun UpArrowIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 2.dp.toPx()
        val width = size.width
        val height = size.height
        val top = Offset(width / 2f, height * 0.18f)
        // 竖线。
        drawLine(tint, top, Offset(width / 2f, height * 0.82f), stroke, StrokeCap.Round)
        // 左右箭头翼。
        drawLine(tint, top, Offset(width * 0.25f, height * 0.45f), stroke, StrokeCap.Round)
        drawLine(tint, top, Offset(width * 0.75f, height * 0.45f), stroke, StrokeCap.Round)
    }
}

/**
 * 停止录音图标：实心圆。
 *
 * 与停止对话的实心方块区分，两者不共用同一图标绘制。
 *
 * @param tint 颜色
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun RecordingStopIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawCircle(color = tint, radius = size.minDimension / 2f)
    }
}

/**
 * 输入区加号附件入口。
 *
 * 弹出层按枚举顺序展示入口，文案与入口一一对应。
 *
 * @param titleResId 入口文案资源 ID
 * @author Joker.X
 */
internal enum class AiComposerAttachAction(@StringRes val titleResId: Int) {
    /** 选择图片。 */
    IMAGE(AiRes.string.ai_composer_attach_image),

    /** 选择文件。 */
    FILE(AiRes.string.ai_composer_attach_file),

    /** 选择文件夹。 */
    FOLDER(AiRes.string.ai_composer_attach_folder),

    /** 手动输入路径。 */
    PATH(AiRes.string.ai_composer_attach_path),
}

/**
 * 附件入口图标。
 *
 * 图片与文件复用图片、文件语义图标，文件夹与手动路径分别用文件夹和键盘图标，
 * 与菜单项文案一一对应。
 *
 * @param action 附件入口
 * @return 图标资源 ID
 * @author Joker.X
 */
private fun attachActionIcon(action: AiComposerAttachAction): Int = when (action) {
    AiComposerAttachAction.IMAGE -> AiRes.drawable.ic_tabler_photo
    AiComposerAttachAction.FILE -> AiRes.drawable.ic_tabler_file
    AiComposerAttachAction.FOLDER -> AiRes.drawable.ic_tabler_folder
    AiComposerAttachAction.PATH -> AiImplRes.drawable.ic_tabler_keyboard
}

/**
 * 输入行左侧槽位。
 *
 * 加号与取消录音共用一个按钮实例：图标、无障碍描述与点击回调按 [action] 取值，
 * 同一时刻只渲染一种内容，尺寸恒为 [ComposerActionButtonSize]。
 *
 * @param action 左侧槽位语义
 * @param onAddMenuAction 选中附件入口回调
 * @param onCancelRecord 取消录音回调
 * @param onDebugClick 打开当前对话调试页回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ComposerLeadingSlot(
    action: ComposerLeadingAction,
    onAddMenuAction: (AiComposerAttachAction) -> Unit,
    onCancelRecord: () -> Unit,
    onDebugClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 菜单与加号共用同一个锚点容器，从按钮上方展开，不占用底部弹出层。
    var addMenuExpanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        ComposerIconButton(
            painter = painterResource(
                when (action) {
                    ComposerLeadingAction.ADD -> CoreRes.drawable.ic_tabler_plus
                    ComposerLeadingAction.CANCEL_RECORD -> CoreRes.drawable.ic_tabler_x
                },
            ),
            contentDescription = stringResource(
                when (action) {
                    ComposerLeadingAction.ADD -> AiRes.string.ai_composer_add
                    ComposerLeadingAction.CANCEL_RECORD -> AiRes.string.ai_composer_record_cancel
                },
            ),
            onClick = when (action) {
                ComposerLeadingAction.ADD -> {
                    { addMenuExpanded = true }
                }
                ComposerLeadingAction.CANCEL_RECORD -> onCancelRecord
            },
        )
        // 只有加号形态挂载菜单，取消录音形态不参与弹出层组合。
        if (action == ComposerLeadingAction.ADD) {
            AppListPopup(
                show = addMenuExpanded,
                onDismissRequest = { addMenuExpanded = false },
                position = AppPopupPosition.CONTEXT_MENU,
                alignment = AppPopupAlignment.BOTTOM_START,
                groups = buildList {
                    add(
                        AppDropdownGroup(
                            items = AiComposerAttachAction.entries.map { attachAction ->
                                AppDropdownItem(
                                    text = stringResource(attachAction.titleResId),
                                    // 附件入口按图片、文件、文件夹与手动路径各给一个图标。
                                    icon = { iconModifier ->
                                        CommonIcon(
                                            painter = painterResource(attachActionIcon(attachAction)),
                                            contentDescription = null,
                                            modifier = iconModifier,
                                            size = null,
                                            tint = AppColors.onSurfaceVariantSummary,
                                        )
                                    },
                                    onClick = {
                                        addMenuExpanded = false
                                        onAddMenuAction(attachAction)
                                    },
                                )
                            },
                        ),
                    )
                    // 调试入口单独成组放在附件入口下方，只在调试构建可见。
                    if (AgentDebugTrace.available) {
                        add(
                            AppDropdownGroup(
                                items = listOf(
                                    AppDropdownItem(
                                        text = stringResource(AiImplRes.string.ai_debug_menu_title),
                                        icon = { iconModifier ->
                                            CommonIcon(
                                                painter = painterResource(CoreRes.drawable.ic_tabler_list_check),
                                                contentDescription = null,
                                                modifier = iconModifier,
                                                size = null,
                                                tint = AppColors.onSurfaceVariantSummary,
                                            )
                                        },
                                        onClick = {
                                            addMenuExpanded = false
                                            onDebugClick()
                                        },
                                    ),
                                ),
                            ),
                        )
                    }
                },
            )
        }
    }
}

/**
 * 输入行右侧动作槽。
 *
 * 语音、发送、停止对话与停止录音四种语义共用一个按钮实例：图标、底色、点击与长按行为
 * 按 [action] 取值，同一时刻只组合一种内容。尺寸恒为 [ComposerActionButtonSize]，
 * 语义切换不改变按钮宽度，收起与展开因此共用同一个槽位。
 *
 * 发送与停止对话使用主题色实底；停止录音使用次级容器实底与主文字色实心圆图标，
 * 与停止对话的实心方块区分，两者不共用图标与配色。
 *
 * @param action 动作槽语义
 * @param voiceEnabled 语音输入是否可用
 * @param runControls 运行控制入口
 * @param onStartRecord 开始录音回调
 * @param onSend 提交任务回调
 * @param onStopRecord 停止录音回调
 * @param onTogglePause 长按停止对话按钮切换暂停 / 继续回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ComposerActionSlot(
    action: ComposerSlotAction,
    voiceEnabled: Boolean,
    runControls: AiRunControls,
    onStartRecord: () -> Unit,
    onSend: () -> Unit,
    onStopRecord: () -> Unit,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val voiceLabel = stringResource(AiRes.string.ai_composer_voice)
    val sendLabel = stringResource(AiRes.string.ai_composer_send)
    val stopRunLabel = stringResource(ImplRes.string.ai_chat_run_stop)
    val stopRecordLabel = stringResource(AiRes.string.ai_composer_record_stop)
    ComposerButtonSurface(
        onClick = when (action) {
            ComposerSlotAction.VOICE -> onStartRecord
            ComposerSlotAction.SEND -> onSend
            ComposerSlotAction.STOP_RUN -> runControls.onStop
            ComposerSlotAction.STOP_RECORD -> onStopRecord
        },
        enabled = action != ComposerSlotAction.VOICE || voiceEnabled,
        onLongClick = if (action == ComposerSlotAction.STOP_RUN) onTogglePause else null,
        // 发送与停止对话为主题色实底，语音入口与停止录音跟随材质默认外观。
        container = when (action) {
            // 中性动作与卡片动作按钮同色；发送与停止对话保持主题色。
            ComposerSlotAction.VOICE, ComposerSlotAction.STOP_RECORD -> AppColors.secondaryContainer
            ComposerSlotAction.SEND, ComposerSlotAction.STOP_RUN -> AppColors.primary
        },
        modifier = modifier,
    ) {
        when (action) {
            ComposerSlotAction.VOICE -> CommonIcon(
                painter = painterResource(AiRes.drawable.ic_tabler_microphone),
                contentDescription = voiceLabel,
                tint = if (voiceEnabled) AppColors.onSurface else AppColors.disabledOnSurface,
            )
            ComposerSlotAction.SEND -> UpArrowIcon(
                tint = AppColors.onPrimary,
                modifier = Modifier
                    .size(22.dp)
                    .semantics { contentDescription = sendLabel },
            )
            ComposerSlotAction.STOP_RUN -> CommonIcon(
                painter = painterResource(ImplRes.drawable.ic_tabler_square_filled),
                contentDescription = stopRunLabel,
                size = SizeIconInline,
                tint = AppColors.onPrimary,
            )
            ComposerSlotAction.STOP_RECORD -> RecordingStopIcon(
                tint = AppColors.onSurface,
                modifier = Modifier
                    .size(14.dp)
                    .semantics { contentDescription = stopRecordLabel },
            )
        }
    }
}

/**
 * 左侧槽位浅色与深色预览：加号与取消录音。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ComposerLeadingSlotPreview() {
    AppTheme {
        Row(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalLarge),
        ) {
            ComposerLeadingSlot(
                action = ComposerLeadingAction.ADD,
                onAddMenuAction = {},
                onCancelRecord = {},
            )
            ComposerLeadingSlot(
                action = ComposerLeadingAction.CANCEL_RECORD,
                onAddMenuAction = {},
                onCancelRecord = {},
            )
        }
    }
}

/**
 * 动作槽浅色与深色预览：语音、发送、停止对话与停止录音四种语义。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ComposerActionSlotPreview() {
    AppTheme {
        AppRow(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
            fillMaxWidth = false,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalLarge),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComposerSlotAction.entries.forEach { action ->
                ComposerActionSlot(
                    action = action,
                    voiceEnabled = true,
                    runControls = AiRunControls(phase = AgentRunPhase.RUNNING),
                    onStartRecord = {},
                    onSend = {},
                    onStopRecord = {},
                    onTogglePause = {},
                )
            }
        }
    }
}
