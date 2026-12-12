package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.impl.model.McpEditorError
import com.joker.defthand.feature.ai.impl.model.McpEditorErrorCode
import com.joker.defthand.feature.ai.impl.model.McpServerEditorDraft
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * MCP 服务器编辑弹层的表单快照。
 *
 * 弹层内容由全局宿主在 Scaffold 域渲染，与发起编辑的页面组合树分离；快照保存最近一次组合传入的
 * 草稿、校验状态、测试状态与回调，弹层内容每次组合读取快照，因此始终展示最新草稿。
 *
 * @author Joker.X
 */
private class McpEditorSheetState {
    /** 编辑草稿，null 表示弹层内容不再展示。 */
    var draft: McpServerEditorDraft? by mutableStateOf(null)

    /** 表单校验错误。 */
    var error: McpEditorError? by mutableStateOf(null)

    /** 连接测试状态。 */
    var testState: McpServerTestState by mutableStateOf(McpServerTestState.Idle)

    /** 是否正在保存。 */
    var saving: Boolean by mutableStateOf(false)

    /** 请求头编辑区是否展开，打开时按已有请求头决定。 */
    var headersExpanded: Boolean by mutableStateOf(false)

    /** 关闭回调。 */
    var onDismiss: () -> Unit = {}

    /** 名称变化回调。 */
    var onNameChange: (String) -> Unit = {}

    /** 地址变化回调。 */
    var onUrlChange: (String) -> Unit = {}

    /** Token 变化回调。 */
    var onTokenChange: (String) -> Unit = {}

    /** 添加请求头回调。 */
    var onHeaderAdd: () -> Unit = {}

    /** 删除请求头回调。 */
    var onHeaderRemove: (Int) -> Unit = {}

    /** 请求头名称变化回调。 */
    var onHeaderNameChange: (Int, String) -> Unit = { _, _ -> }

    /** 请求头取值变化回调。 */
    var onHeaderValueChange: (Int, String) -> Unit = { _, _ -> }

    /** 测试连接回调。 */
    var onTest: () -> Unit = {}

    /** 保存回调。 */
    var onSave: () -> Unit = {}

    /** 删除回调。 */
    var onDelete: () -> Unit = {}
}

/**
 * MCP 服务器编辑弹层。
 *
 * 新增与编辑共用同一套输入：名称、端点地址、Bearer Token 与可选请求头。多字段表单由全局底部弹层
 * 承载，标题栏左侧关闭、右侧保存；Token 由输入卡片的密码显隐提供明文查看，保存前可测试连接，
 * 成功时展示协议版本与工具数量。
 *
 * @param draft 编辑草稿，null 表示弹层关闭
 * @param error 表单校验错误
 * @param testState 连接测试状态
 * @param saving 是否正在保存
 * @param onDismiss 关闭回调
 * @param onNameChange 名称变化回调
 * @param onUrlChange 地址变化回调
 * @param onTokenChange Token 变化回调
 * @param onHeaderAdd 添加请求头回调
 * @param onHeaderRemove 删除请求头回调
 * @param onHeaderNameChange 请求头名称变化回调
 * @param onHeaderValueChange 请求头取值变化回调
 * @param onTest 测试连接回调
 * @param onSave 保存回调
 * @param onDelete 删除回调，新增草稿不展示删除入口
 * @author Joker.X
 */
@Composable
internal fun McpServerEditorDialog(
    draft: McpServerEditorDraft?,
    error: McpEditorError?,
    testState: McpServerTestState,
    saving: Boolean,
    onDismiss: () -> Unit,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onHeaderAdd: () -> Unit,
    onHeaderRemove: (Int) -> Unit,
    onHeaderNameChange: (Int, String) -> Unit,
    onHeaderValueChange: (Int, String) -> Unit,
    onTest: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    // 表单快照写入当前组合的草稿与回调，供全局弹层内容读取。
    val state = remember { McpEditorSheetState() }
    state.draft = draft
    state.error = error
    state.testState = testState
    state.saving = saving
    state.onDismiss = onDismiss
    state.onNameChange = onNameChange
    state.onUrlChange = onUrlChange
    state.onTokenChange = onTokenChange
    state.onHeaderAdd = onHeaderAdd
    state.onHeaderRemove = onHeaderRemove
    state.onHeaderNameChange = onHeaderNameChange
    state.onHeaderValueChange = onHeaderValueChange
    state.onTest = onTest
    state.onSave = onSave
    state.onDelete = onDelete

    val open = draft != null
    LaunchedEffect(open) {
        if (open) {
            // 打开时按已有的请求头决定编辑区初始展开状态。
            state.headersExpanded = state.draft?.headers?.isNotEmpty() == true
            // 标题在打开时解析：新增与编辑共用同一份弹层内容。
            AppBottomSheetState.showContent(
                title = AppBottomSheetState.resolveString(
                    if (state.draft?.isNew != false) {
                        AiImplRes.string.ai_mcp_new_title
                    } else {
                        AiImplRes.string.ai_mcp_edit_title
                    },
                ),
                options = AppSheetOptions(
                    // 标题栏左右与其它表单弹层一致：左侧关闭、右侧保存，均带页面同等边距。
                    startAction = {
                        AppIconButton(
                            onClick = state.onDismiss,
                            modifier = Modifier.padding(start = SpaceHorizontalMedium),
                            enabled = !state.saving,
                        ) {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_x),
                                contentDescription = stringResource(AiImplRes.string.ai_mcp_cancel),
                            )
                        }
                    },
                    endAction = {
                        AppIconButton(
                            onClick = { if (!state.saving) state.onSave() },
                            modifier = Modifier.padding(end = SpaceHorizontalMedium),
                            enabled = !state.saving,
                        ) {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_check),
                                contentDescription = stringResource(AiImplRes.string.ai_mcp_save),
                            )
                        }
                    },
                    // 内容自带左右边距，弹层不再叠加外框留白。
                    outsideMargin = DpSize.Zero,
                    insideMargin = DpSize.Zero,
                ),
                onDismissRequest = { state.onDismiss() },
                content = { McpServerEditorSheetContent(state = state) },
            )
        } else {
            AppBottomSheetState.hide()
        }
    }
    // 页面离开组合时收起弹层，避免残留内容覆盖其它页面。
    DisposableEffect(Unit) {
        onDispose {
            if (state.draft != null) {
                AppBottomSheetState.hide()
            }
        }
    }
}

/**
 * MCP 服务器编辑弹层内容。
 *
 * 字段顺序与保存校验一致：基础连接信息、自定义请求头、测试结果与删除入口。
 *
 * @param state 表单快照
 * @author Joker.X
 */
@Composable
private fun McpServerEditorSheetContent(state: McpEditorSheetState) {
    val settings = LocalAppSettings.current
    // 关闭动画期间草稿可能已置空，内容不再展示。
    val draft = state.draft ?: return
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (settings.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        item {
            AppInputView(
                value = draft.name,
                onValueChange = state.onNameChange,
                title = stringResource(AiImplRes.string.ai_mcp_name),
                enabled = !state.saving,
                showClearButton = true,
            )
        }
        item {
            AppInputView(
                value = draft.url,
                onValueChange = state.onUrlChange,
                title = stringResource(AiImplRes.string.ai_mcp_url),
                enabled = !state.saving,
                showClearButton = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
        item {
            AppInputView(
                value = draft.token,
                onValueChange = state.onTokenChange,
                title = stringResource(AiImplRes.string.ai_mcp_token),
                enabled = !state.saving,
                showClearButton = true,
                showPasswordToggle = true,
            )
        }
        item {
            McpHeaderEditor(
                headers = draft.headers,
                errorIndex = state.error?.headerIndex ?: -1,
                expanded = state.headersExpanded,
                enabled = !state.saving,
                onExpandedChange = { expanded -> state.headersExpanded = expanded },
                onAdd = state.onHeaderAdd,
                onRemove = state.onHeaderRemove,
                onNameChange = state.onHeaderNameChange,
                onValueChange = state.onHeaderValueChange,
            )
        }
        state.error?.let { failure ->
            item {
                AppText(
                    text = mcpEditorErrorText(failure),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                )
            }
        }
        item {
            McpTestSection(
                state = state.testState,
                enabled = !state.saving,
                onTest = state.onTest,
            )
        }
        if (!draft.isNew) {
            item {
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_mcp_delete),
                    onClick = state.onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.saving,
                    tone = AppTextButtonTone.FILLED,
                    containerColor = AppColors.error,
                )
            }
        }
    }
}

/**
 * 表单校验错误文案。
 *
 * 请求头错误附带从 1 开始的行号，便于与界面上的行顺序对应。
 *
 * @param error 校验错误
 * @return 可展示的错误说明
 * @author Joker.X
 */
@Composable
internal fun mcpEditorErrorText(error: McpEditorError): String {
    val index = error.headerIndex + 1
    return when (error.code) {
        McpEditorErrorCode.NAME_REQUIRED -> stringResource(AiImplRes.string.ai_mcp_error_name_required)
        McpEditorErrorCode.INVALID_URL -> stringResource(AiImplRes.string.ai_mcp_error_url)
        McpEditorErrorCode.HEADER_NAME_FORBIDDEN ->
            stringResource(AiImplRes.string.ai_mcp_error_header_name, index)

        McpEditorErrorCode.HEADER_NAME_CHARSET ->
            stringResource(AiImplRes.string.ai_mcp_error_header_charset, index)

        McpEditorErrorCode.HEADER_NAME_DUPLICATED ->
            stringResource(AiImplRes.string.ai_mcp_error_header_duplicate, index)

        McpEditorErrorCode.HEADER_VALUE_INVALID ->
            stringResource(AiImplRes.string.ai_mcp_error_header_value, index)
    }
}

/**
 * 编辑弹层浅色与深色预览。
 *
 * 展示已填写名称、地址、Token 与请求头的编辑形态，用于检查输入卡片、请求头分组、测试入口与删除入口排布。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpServerEditorDialogPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    serverId = "preview-server",
                    name = "Weather API",
                    url = "https://mcp.example.com/mcp",
                    token = "preview-token",
                    headers = listOf(ProviderCustomHeader(name = "X-Tenant", value = "acme")),
                )
                headersExpanded = true
            },
        )
    }
}
