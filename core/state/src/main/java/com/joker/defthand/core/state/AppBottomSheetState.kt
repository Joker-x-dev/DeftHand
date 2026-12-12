package com.joker.defthand.core.state

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.github.suqi8.coui.kmp.layout.BottomSheetDefaults

/**
 * 底部弹出层外观配置。
 *
 * 与 COUI `OverlayBottomSheet` 的属性一一对应，颜色为空时使用 COUI 主题默认值。
 *
 * @param startAction 标题左侧自定义内容
 * @param endAction 标题右侧自定义内容
 * @param backgroundColor 无材质模糊时的面板底色，为空时使用 COUI 默认值
 * @param enableWindowDim 是否启用窗口遮罩
 * @param cornerRadius 顶部圆角半径
 * @param sheetMaxWidth 最大宽度
 * @param onDismissFinished 关闭动画完成回调
 * @param outsideMargin 弹出层外部边距
 * @param insideMargin 弹出层内部边距
 * @param defaultWindowInsetsPadding 是否应用默认窗口插入内边距
 * @param dragHandleColor 拖拽指示器颜色，为空时使用 COUI 默认值
 * @param showDragHandle 是否显示顶部拖拽指示器，缺省显示
 * @param allowDismiss 是否允许通过拖拽或返回手势关闭
 * @param enableNestedScroll 是否允许内容嵌套滚动
 */
@Immutable
data class AppSheetOptions(
    val startAction: (@Composable () -> Unit)? = null,
    val endAction: (@Composable () -> Unit)? = null,
    val backgroundColor: Color? = null,
    val enableWindowDim: Boolean = true,
    val cornerRadius: Dp = BottomSheetDefaults.cornerRadius,
    val sheetMaxWidth: Dp = BottomSheetDefaults.maxWidth,
    val onDismissFinished: (() -> Unit)? = null,
    val outsideMargin: DpSize = BottomSheetDefaults.outsideMargin,
    val insideMargin: DpSize = BottomSheetDefaults.insideMargin,
    val defaultWindowInsetsPadding: Boolean = true,
    val dragHandleColor: Color? = null,
    val showDragHandle: Boolean = true,
    val allowDismiss: Boolean = true,
    val enableNestedScroll: Boolean = true,
)

/**
 * 全局底部弹出层状态。
 *
 * 底部弹出层的展示、关闭与内容统一由本对象持有，业务层调用 [showContent] 即可打开，
 * 无需在页面或 ViewModel 中维护开关变量与关闭方法；内容由全局宿主
 * [com.joker.defthand.core.ui.component.sheet.AppBottomSheetHost] 统一渲染。
 *
 * ```kotlin
 * AppBottomSheetState.showContent(title = "选择操作") {
 *     // 任意自定义布局
 * }
 * ```
 *
 * @author Joker.X
 */
@Stable
object AppBottomSheetState {

    /**
     * 底部弹出层配置。
     *
     * @param content 自定义内容
     * @param title 标题，为空时不展示
     * @param onDismissRequest 关闭回调，为空时不额外处理
     * @param options 外观配置，透传给 COUI `OverlayBottomSheet`
     */
    data class Config(
        val content: @Composable () -> Unit,
        val title: String? = null,
        val onDismissRequest: (() -> Unit)? = null,
        val options: AppSheetOptions = AppSheetOptions(),
    )

    private val _config = MutableStateFlow<Config?>(null)

    /** 对外暴露的只读配置，为空时不展示弹出层。 */
    val config: StateFlow<Config?> = _config.asStateFlow()

    /** 应用上下文，用于解析字符串资源。 */
    @Volatile
    private var applicationContext: Context? = null

    /**
     * 绑定应用上下文。
     *
     * @param context 应用上下文
     */
    fun initialize(context: Context) {
        applicationContext = context.applicationContext
    }

    /**
     * 解析字符串资源。
     *
     * 供需要在 ViewModel 等非组合作用域组合文案的业务层使用。
     *
     * @param resId 字符串资源 ID
     * @return 解析后的文本；上下文未绑定时返回空字符串
     */
    fun resolveString(@StringRes resId: Int): String {
        return applicationContext?.getString(resId).orEmpty()
    }

    /**
     * 解析带格式参数的字符串资源。
     *
     * @param resId 字符串资源 ID
     * @param formatArgs 格式化参数
     * @return 解析后的文本；上下文未绑定时返回空字符串
     */
    fun resolveString(@StringRes resId: Int, vararg formatArgs: Any): String {
        return applicationContext?.getString(resId, *formatArgs).orEmpty()
    }

    /**
     * 展示底部弹出层。
     *
     * @param content 自定义内容
     * @param title 标题，为空时不展示
     * @param onDismissRequest 关闭回调
     * @param options 外观配置
     */
    fun showContent(
        content: @Composable () -> Unit,
        title: String? = null,
        onDismissRequest: (() -> Unit)? = null,
        options: AppSheetOptions = AppSheetOptions(),
    ) {
        _config.value = Config(
            content = content,
            title = title,
            onDismissRequest = onDismissRequest,
            options = options,
        )
    }

    /**
     * 关闭底部弹出层。
     */
    fun hide() {
        _config.value = null
    }
}
