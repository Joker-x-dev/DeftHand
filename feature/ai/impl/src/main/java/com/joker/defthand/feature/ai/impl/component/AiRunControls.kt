package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Immutable
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase

/**
 * 当前运行的控制入口集合。
 *
 * 把运行阶段与暂停、继续、停止三个命令打包成单个参数，供输入框停止按钮读取；
 * 状态行与消息流不再持有运行控制入口。
 *
 * @param phase 当前运行阶段
 * @param onPause 暂停当前运行回调
 * @param onResume 继续当前运行回调
 * @param onStop 停止当前运行回调
 * @author Joker.X
 */
@Immutable
internal class AiRunControls(
    val phase: AgentRunPhase = AgentRunPhase.IDLE,
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onStop: () -> Unit = {},
) {

    /** 是否处于活动阶段，运行中、已暂停与等待审批都需要展示运行入口。 */
    val isActive: Boolean
        get() = phase.isActive

    /** 是否已暂停，长按停止按钮据此在「继续」与「暂停」之间切换。 */
    val isPaused: Boolean
        get() = phase == AgentRunPhase.PAUSED
}

/**
 * 输入行左侧槽位语义。
 *
 * 编辑形态固定为加号，录音形态换成取消录音；左侧槽位只保留一个实例，内容由形态决定。
 *
 * @author Joker.X
 */
internal enum class ComposerLeadingAction {

    /** 空闲、有可发送内容与对话运行中：加号，打开附件操作栏。 */
    ADD,

    /** 录音中：取消录音。 */
    CANCEL_RECORD,
}

/**
 * 输入行右侧动作槽的四种语义。
 *
 * 语音、发送、停止对话与停止录音共用一个按钮实例，同一时刻只渲染一种图标与底色；
 * 停止对话使用主题色实底，停止录音跟随材质默认外观，两者的图标与配色互不复用。
 *
 * @author Joker.X
 */
internal enum class ComposerSlotAction {

    /** 空闲且无可发送内容：语音入口。 */
    VOICE,

    /** 空闲且有可发送内容：发送。 */
    SEND,

    /** 对话运行中（含暂停与等待审批）：停止对话，长按在暂停与继续之间切换。 */
    STOP_RUN,

    /** 录音中：停止录音。 */
    STOP_RECORD,
}

/**
 * 输入行两端槽位的组合状态。
 *
 * @param leading 左侧槽位语义
 * @param trailing 右侧动作槽语义
 * @author Joker.X
 */
internal data class ComposerSlotState(
    val leading: ComposerLeadingAction,
    val trailing: ComposerSlotAction,
)

/**
 * 计算输入行两端槽位。
 *
 * 状态映射：录音中为「取消 + 停止录音」；对话运行中为「加号 + 停止对话」；
 * 有可发送内容为「加号 + 发送」；其余为「加号 + 麦克风」。
 * 录音优先于运行阶段与输入内容，录音形态不会出现发送按钮。
 *
 * @param recording 是否处于录音形态
 * @param runControls 当前运行控制入口
 * @param hasContent 输入或附件是否非空
 * @return 两端槽位状态，任何组合都返回唯一确定值
 * @author Joker.X
 */
internal fun composerSlotState(
    recording: Boolean,
    runControls: AiRunControls,
    hasContent: Boolean,
): ComposerSlotState = when {
    recording -> ComposerSlotState(
        leading = ComposerLeadingAction.CANCEL_RECORD,
        trailing = ComposerSlotAction.STOP_RECORD,
    )

    runControls.isActive -> ComposerSlotState(
        leading = ComposerLeadingAction.ADD,
        trailing = ComposerSlotAction.STOP_RUN,
    )

    hasContent -> ComposerSlotState(
        leading = ComposerLeadingAction.ADD,
        trailing = ComposerSlotAction.SEND,
    )

    else -> ComposerSlotState(
        leading = ComposerLeadingAction.ADD,
        trailing = ComposerSlotAction.VOICE,
    )
}
