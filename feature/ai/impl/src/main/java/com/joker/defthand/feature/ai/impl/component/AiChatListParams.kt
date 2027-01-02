package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.runtime.convert.TraceOffer
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.tts.AiTtsPlayer

/**
 * 对话消息列表的滚动与贴底状态。
 *
 * 列表状态、贴底判定、动画记录与回到底部动作属于同一组滚动语义，聚合成一个参数交给列表，
 * 避免列表入口参数无限增长。
 *
 * @param listState 列表滚动状态
 * @param atBottom 是否贴近底部
 * @param animationTracker 消息动画记录
 * @param onJumpToBottom 回到底部回调
 * @author Joker.X
 */
@Immutable
internal data class AiChatListScroll(
    val listState: LazyListState,
    val atBottom: Boolean,
    val animationTracker: AiMessageAnimationTracker,
    val onJumpToBottom: () -> Unit,
)

/**
 * 对话消息列表的朗读渲染状态。
 *
 * @param enabled 是否显示朗读入口
 * @param activeId 正在朗读的消息标识
 * @param spokenText 当前朗读句子的文本
 * @param controller 朗读控制器，预览中为空
 * @author Joker.X
 */
@Immutable
internal data class AiChatListTts(
    val enabled: Boolean,
    val activeId: String?,
    val spokenText: String?,
    val controller: AiTtsPlayer?,
)

/**
 * 对话消息列表的让位尺寸。
 *
 * @param top 列表顶部让位高度
 * @param bottom 列表底部让位高度
 * @param jumpButtonBottom 回到底部按钮的底部让位高度
 * @author Joker.X
 */
@Immutable
internal data class AiChatListInsets(
    val top: Dp,
    val bottom: Dp,
    val jumpButtonBottom: Dp,
)

/**
 * 对话消息列表的消息操作回调。
 *
 * @param onRewind 回退用户消息回调
 * @param onRegenerate 重新生成本轮回复回调
 * @param onDelete 删除本轮回调
 * @param onBranch 以本轮为终点创建分支回调
 * @param onResolveImage 步骤截图相对路径的解析器
 * @param onPreviewImage 查看步骤截图大图回调
 * @param traceOffer 获取转存提示
 * @param onConvertTrace 转存指定消息的操作回调
 * @param onPrefillSuggestion 把对话建议预填到输入框回调
 * @param onApprove 允许工具审批回调
 * @param onReject 拒绝工具审批回调
 * @param onSaveGeneratedImages 保存生成图片到系统相册回调
 * @param onShareGeneratedImage 分享生成图片回调
 * @param onEditGeneratedImage 把生成图片载入输入栏继续改图回调
 * @param onStopSubagent 停止单个运行中的子智能体回调
 * @param loadSubagentSnapshot 读取子智能体完整详情回调
 * @author Joker.X
 */
@Immutable
internal data class AiChatListActions(
    val onRewind: (AiChatEntry.User) -> Unit,
    val onRegenerate: (AiChatEntry.Assistant) -> Unit,
    val onDelete: (AiChatEntry.Assistant) -> Unit,
    val onBranch: (AiChatEntry.Assistant) -> Unit,
    val onResolveImage: (String?) -> java.io.File?,
    val onPreviewImage: (java.io.File) -> Unit,
    val onConvertTrace: (String, AiReplySuggestionAction) -> Unit,
    val traceOffer: suspend (AiChatEntry.Assistant) -> TraceOffer?,
    val onPrefillSuggestion: (String) -> Unit,
    val onApprove: (String) -> Unit,
    val onReject: (String) -> Unit,
    val onSaveGeneratedImages: (List<String>) -> Unit = {},
    val onShareGeneratedImage: (String) -> Unit = {},
    val onEditGeneratedImage: (String) -> Unit = {},
    val onStopSubagent: (com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot) -> Unit = {},
    val loadSubagentSnapshot: suspend (com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot) -> com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot? = { null },
)

/**
 * 对话消息列表的上下文压缩状态。
 *
 * @param running 压缩是否进行中
 * @param text 压缩结果提示文案
 * @param compactRun 当前运行是否为压缩操作
 * @author Joker.X
 */
@Immutable
internal data class AiChatListCompaction(
    val running: Boolean = false,
    val text: String? = null,
    val compactRun: Boolean = false,
)