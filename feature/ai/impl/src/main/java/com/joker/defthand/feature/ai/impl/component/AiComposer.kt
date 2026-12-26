package com.joker.defthand.feature.ai.impl.component

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hjq.permissions.permission.PermissionLists
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.permission.RuntimePermission
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.dialog.AppDialog
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.mergeVoiceText
import com.joker.defthand.feature.ai.impl.runtime.voice.partialText
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechInputViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction

/**
 * AI 页面底部输入胶囊。
 *
 * 对齐设计稿的四种形态：
 * 1. 未聚焦：单行胶囊，加号、占位文本与语音，文字垂直居中；
 * 2. 聚焦：展开为圆角矩形，文本框在上、操作行在下；
 * 3. 聚焦且有文字：操作行右侧在语音之后追加主色发送按钮；
 * 4. 录音：整行切换为取消、识别文本 / 波形与停止录音，录音态不出现发送、上下文环与模型选择。
 *
 * 加号在收起态与展开态都打开同一个附件操作栏：图片、文件、文件夹与手动路径。
 *
 * @param contract 输入胶囊契约
 * @param conversationId 输入任务和附件所属会话
 * @param imeTargetVisible 键盘目标是否可见：动画开始时即切换，输入框随之展开或折叠
 * @param onSend 提交任务回调，参数为待发送附件，返回输入是否被接受
 * @param runControls 运行控制入口：生成中右下角换成停止按钮，长按在暂停与继续之间切换
 * @param onDebugClick 打开当前对话调试页回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiComposer(
    contract: AiComposerContract,
    conversationId: String?,
    imeTargetVisible: Boolean = false,
    onSend: (List<AiComposerAttachment>) -> Boolean,
    runControls: AiRunControls = AiRunControls(),
    onDebugClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    // 切换会话时取消图片读取和语音启动任务，保留输入栏布局。
    val scope = key(conversationId) { rememberCoroutineScope() }
    // 任务输入来自契约，输入变化直接回写契约动作。
    val task by contract.taskDraft.collectAsStateWithLifecycle()
    // 待发送附件：图片进入多模态输入，文件、文件夹与路径写入请求正文的附件清单。
    val attachments = remember(conversationId) { mutableStateListOf<AiComposerAttachment>() }
    // 生图卡片投递的继续改图图片，收集后追加为输入附件并清空通道。
    LaunchedEffect(conversationId) {
        AiComposerPendingAttachments.pending.collect { pending ->
            if (pending.isNotEmpty()) {
                pending.forEach { attachment ->
                    if (attachments.none { existing -> existing.id == attachment.id }) attachments.add(attachment)
                }
                AiComposerPendingAttachments.clear()
            }
        }
    }
    // 手动输入路径的弹窗输入值。
    var pathInput by remember(conversationId) { mutableStateOf("") }
    var pathDialogVisible by remember(conversationId) { mutableStateOf(false) }
    val photoPicker = key(conversationId) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickMultipleVisualMedia(),
        ) { uris ->
            uris.forEach { uri ->
                scope.launch {
                    val attachment = withContext(Dispatchers.IO) {
                        AiComposerAttachmentReader.readImage(context, uri)
                    }
                    if (attachment != null) attachments.add(attachment)
                }
            }
        }
    }
    val filePicker = key(conversationId) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            uris.forEach { uri -> attachments.add(AiComposerAttachmentReader.readFile(context, uri)) }
        }
    }
    val folderPicker = key(conversationId) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            if (uri != null) attachments.add(AiComposerAttachmentReader.readFolder(context, uri))
        }
    }
    // 录音状态：点击语音进入，取消、停止或发送后退出。
    var recording by remember(conversationId) { mutableStateOf(false) }
    // 模型选择菜单展开状态：展开时操作行保持可见，模型芯片有稳定的展开位置。
    var modelMenuExpanded by remember(conversationId) { mutableStateOf(false) }
    // 语音识别运行时：开关、运行状态与结果都来自语音设置与识别控制器。
    val speechInput: AiSpeechInputViewModel = hiltViewModel()
    val recognitionEnabled by speechInput.enabled.collectAsState()
    val recognitionState by speechInput.state.collectAsState()
    // 开始识别前的输入文本，识别结果追加在它之后。
    var voiceBase by remember(conversationId) { mutableStateOf("") }
    // 语音启动等待设置水合期间阻止重复受理。
    var voiceStarting by remember(conversationId) { mutableStateOf(false) }
    // 识别中的实时文本，录音形态下展示给用户确认。
    val recognitionText = recognitionState.partialText
    // 录音波形的归一化音量，只跟随识别状态中的真实采样结果。
    val recognitionLevel = (recognitionState as? AiRecognitionState.Listening)?.level ?: 0f
    // 识别失败提示文案，状态变化时弹出一次。
    val recognitionErrorText = (recognitionState as? AiRecognitionState.Error)?.failure?.message()
    // 开始语音识别：先确认麦克风权限，授权后进入录音形态。
    val startVoice: () -> Unit = {
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val begin = {
            if (!voiceStarting) {
                voiceStarting = true
                voiceBase = task
                scope.launch {
                    try {
                        if (speechInput.start()) {
                            recording = true
                        } else {
                            // 预检失败时由错误状态收集弹出一次提示，不进入录音形态。
                            recording = false
                        }
                    } finally {
                        voiceStarting = false
                    }
                }
            }
        }
        if (granted) {
            begin()
        } else {
            RuntimePermission.request(
                context = context,
                permissions = arrayOf(PermissionLists.getRecordAudioPermission()),
                nameResId = AiImplRes.string.ai_speech_permission_microphone,
            ) { allowed -> if (allowed) begin() }
        }
    }
    // 实时文本回填：识别过程中持续把当前结果写回输入框。
    LaunchedEffect(speechInput, conversationId) {
        speechInput.state.collect { state ->
            if (state is AiRecognitionState.Listening && state.partial.isNotBlank()) {
                contract.onTaskChange(mergeVoiceText(voiceBase, state.partial))
            }
        }
    }
    // 最终结果回填：识别结果写回输入框，停顿触发的自动发送仍然生效。
    LaunchedEffect(speechInput, conversationId) {
        speechInput.outcomes.collect { outcome ->
            val merged = mergeVoiceText(voiceBase, outcome.text)
            // 停止或取消录音后的最终识别结果写回输入框；停顿触发的自动发送仍然生效。
            val shouldSend = outcome.autoSend
            contract.onTaskChange(merged)
            voiceBase = ""
            recording = false
            if (shouldSend && merged.isNotBlank()) {
                if (onSend(attachments.toList())) attachments.clear()
            }
        }
    }
    LaunchedEffect(recognitionErrorText) {
        if (recognitionErrorText != null) {
            // 识别失败立即退出录音形态，避免残留取消/停止控件并触发重复提示。
            recording = false
            AppSnackbar.show(recognitionErrorText)
            speechInput.dismiss()
        }
    }
    AiComposerContent(
        contract = contract,
        inputState = AiComposerInputState(
            task = task,
            // 键盘展开、已有文本或模型菜单展开时展开为「文本框 + 操作行」；
            // 待发送附件只增加附件条，不改变输入行形态，附件态与收起态共用同一行布局；
            // 运行态不参与展开判定，发送后输入框回到单行，停止按钮由收起态行尾动作槽承载。
            active = imeTargetVisible ||
                task.isNotBlank() ||
                modelMenuExpanded,
            recording = recording,
            voiceEnabled = recognitionEnabled,
            recognitionText = recognitionText,
            recognitionLevel = recognitionLevel,
            attachments = attachments,
            modelMenuExpanded = modelMenuExpanded,
        ),
        inputActions = AiComposerInputActions(
            onTaskChange = contract::onTaskChange,
            onSend = {
                // 发送成功后清空输入并收起键盘，输入框回到单行、占位文字复原。
                if (onSend(attachments.toList())) {
                    attachments.clear()
                    contract.onTaskChange("")
                    keyboard?.hide()
                    focusManager.clearFocus()
                }
            },
            onRemoveAttachment = { id -> attachments.removeAll { attachment -> attachment.id == id } },
            onStartRecord = startVoice,
            onCancelRecord = {
                speechInput.cancel()
                recording = false
                contract.onTaskChange(voiceBase)
                voiceBase = ""
            },
            // 停止录音：结束识别，最终结果由结果收集回写输入框。
            onStopRecord = {
                speechInput.stop()
                recording = false
            },
            // 加号菜单的四类附件入口：选择后立即启动对应的选择器或路径弹窗。
            onAddMenuAction = { action ->
                when (action) {
                    AiComposerAttachAction.IMAGE -> photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )

                    AiComposerAttachAction.FILE -> filePicker.launch(arrayOf("*/*"))
                    AiComposerAttachAction.FOLDER -> folderPicker.launch(null)
                    AiComposerAttachAction.PATH -> {
                        pathInput = ""
                        pathDialogVisible = true
                    }
                }
            },
            onDebugClick = onDebugClick,
            onModelMenuExpandedChange = { modelMenuExpanded = it },
        ),
        interactionSource = interactionSource,
        runControls = runControls,
        // 长按停止按钮在暂停与继续之间切换，不提供独立弹层。
        onTogglePause = {
            if (runControls.isPaused) runControls.onResume() else runControls.onPause()
        },
        modifier = modifier,
    )
    // 手动路径弹窗：只接受绝对路径，添加后进入待发送附件列表。
    AppDialog(
        show = pathDialogVisible,
        onDismissRequest = { pathDialogVisible = false },
        title = stringResource(AiRes.string.ai_composer_attach_path_title),
        summary = stringResource(AiRes.string.ai_composer_attach_path_summary),
        customContent = {
            AppColumn {
                AppInputView(
                    value = pathInput,
                    onValueChange = { pathInput = it },
                    title = stringResource(AiRes.string.ai_composer_attach_path_hint),
                    showClearButton = true,
                )
            }
        },
        content = {
            DialogButtonBar(
                negative = DialogButtonBarAction(
                    text = stringResource(AiRes.string.ai_action_cancel),
                    onClick = { pathDialogVisible = false },
                ),
                positive = DialogButtonBarAction(
                    text = stringResource(AiRes.string.ai_composer_attach_add),
                    enabled = pathInput.trim().startsWith("/"),
                    onClick = {
                        val path = pathInput.trim()
                        if (path.startsWith("/")) {
                            attachments.add(AiComposerAttachmentReader.readPath(path))
                            pathDialogVisible = false
                        }
                    },
                ),
            )
        },
    )
}