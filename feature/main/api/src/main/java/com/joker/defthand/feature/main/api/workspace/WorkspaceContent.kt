package com.joker.defthand.feature.main.api.workspace

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp

/**
 * 工作台内容宿主。
 *
 * 主壳按当前模式渲染对应业务域的工作台页面，页面实现由各域在启动时注册，
 * 主壳因此不依赖任何业务域的实现层。
 *
 * @author Joker.X
 */
object WorkspaceContent {

    /** AI 工作台页面，未注册时为 null。 */
    var ai: (@Composable (Dp, Boolean) -> Unit)? = null

    /** 规则工作台页面，未注册时为 null。 */
    var rule: (@Composable (Dp) -> Unit)? = null

    /** 录制工作台页面，未注册时为 null。 */
    var record: (@Composable (Dp) -> Unit)? = null

    /** 语音操控工作台页面，未注册时为 null。 */
    var voiceControl: (@Composable (Dp) -> Unit)? = null
}
