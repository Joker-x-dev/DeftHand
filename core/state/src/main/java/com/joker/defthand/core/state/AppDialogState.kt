package com.joker.defthand.core.state

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.github.suqi8.coui.kmp.layout.DialogDefaults

/**
 * 对话框按钮配置。
 *
 * @param text 按钮文字
 * @param onClick 点击回调
 * @param isPrimary 是否为推荐操作，映射为 COUI 按钮栏的 recommended 主色胶囊
 * @param enabled 是否可点击，为 false 时按钮置灰且不响应点击
 */
@Immutable
data class AppDialogAction(
    val text: String,
    val onClick: () -> Unit,
    val isPrimary: Boolean = false,
    val enabled: Boolean = true,
)

/**
 * 对话框输入框配置。
 *
 * @param label 输入框标签，为空时不展示
 * @param maxLength 最大输入长度
 * @param keyboardType 键盘类型
 */
@Immutable
data class AppDialogInput(
    val label: String = "",
    val maxLength: Int = Int.MAX_VALUE,
    val keyboardType: KeyboardType = KeyboardType.Text,
)

/**
 * 对话框外观配置。
 *
 * 与 COUI `OverlayDialog` 的属性一一对应，颜色与边距为空时使用 COUI 主题默认值。
 *
 * @param titleColor 标题颜色，为空时使用 COUI 默认值
 * @param summaryColor 摘要颜色，为空时使用 COUI 默认值
 * @param backgroundColor 无材质模糊时的面板底色，为空时使用 COUI 默认值
 * @param enableWindowDim 是否启用遮罩
 * @param onDismissFinished 关闭动画完成回调
 * @param outsideMargin 对话框外部边距，为空时使用 COUI 默认值
 * @param insideMargin 对话框内部边距，为空时使用 COUI 默认值
 * @param defaultWindowInsetsPadding 是否应用默认窗口插入内边距
 * @param maxWidth 最大宽度
 * @param largeScreen 是否覆盖大屏呈现样式，为空时自动检测
 * @param cornerRadius 圆角，为空时使用 COUI 默认值
 */
@Immutable
data class AppDialogOptions(
    val titleColor: Color? = null,
    val summaryColor: Color? = null,
    val backgroundColor: Color? = null,
    val enableWindowDim: Boolean = true,
    val onDismissFinished: (() -> Unit)? = null,
    val outsideMargin: DpSize? = null,
    val insideMargin: DpSize? = null,
    val defaultWindowInsetsPadding: Boolean = true,
    val maxWidth: Dp = DialogDefaults.MaxWidth,
    val largeScreen: Boolean? = null,
    val cornerRadius: Dp? = null,
)

/**
 * 列表对话框条目。
 *
 * @param text 条目标题
 * @param summary 条目说明，为空时不展示
 * @param enabled 是否可点击
 */
@Immutable
data class AppDialogListItem(
    val text: String,
    val summary: String? = null,
    val enabled: Boolean = true,
)

/**
 * 列表对话框配置。
 *
 * @param items 条目列表
 * @param onItemClick 条目点击回调，参数为条目下标
 */
@Immutable
data class AppDialogList(
    val items: List<AppDialogListItem>,
    val onItemClick: (Int) -> Unit,
)

/**
 * 加载对话框配置。
 *
 * @param text 加载提示文案，为空时不展示
 * @param cancel 取消按钮，为空时不可取消
 */
@Immutable
data class AppDialogLoading(
    val text: String? = null,
    val cancel: AppDialogAction? = null,
)

/**
 * 进度对话框配置。
 *
 * @param progress 进度值，取值限制在 [0f..1f]
 * @param cancel 取消按钮，为空时不展示
 */
@Immutable
data class AppDialogProgress(
    val progress: Float,
    val cancel: AppDialogAction? = null,
)

/**
 * 安全确认对话框配置。
 *
 * @param statement 声明段落，为空时不展示
 * @param statementLinkText 声明中可点击的链接文案，为空时不展示链接
 * @param onLinkClick 声明链接点击回调
 * @param checkboxText 「不再提醒」复选框文案，为空时不展示复选框
 * @param initialChecked 复选框初始状态，每次展示时重新应用
 * @param onCheckedChange 复选框状态变化回调
 * @param confirmText 确认按钮文字
 * @param cancelText 取消按钮文字
 * @param onConfirm 确认回调，参数为「不再提醒」的勾选状态
 * @param onCancel 取消回调
 */
@Immutable
data class AppDialogSecurity(
    val statement: String? = null,
    val statementLinkText: String? = null,
    val onLinkClick: (() -> Unit)? = null,
    val checkboxText: String? = null,
    val initialChecked: Boolean = false,
    val onCheckedChange: ((Boolean) -> Unit)? = null,
    val confirmText: String = AppDialogState.DefaultConfirmText,
    val cancelText: String = AppDialogState.DefaultCancelText,
    val onConfirm: (Boolean) -> Unit,
    val onCancel: () -> Unit,
)

/**
 * 全局对话框状态。
 *
 * 基于 COUI 浮层对话框封装的统一入口，参数命名与 COUI 保持一致。
 * 通过 [config] 驱动 MainActivity 中的全局宿主渲染，任意线程与任意业务层一行代码即可触发：
 *
 * ```kotlin
 * // 确认框
 * AppDialogState.confirm(
 *     title = "确认退出",
 *     summary = "确定要退出登录吗？",
 *     onConfirm = { logout() },
 * )
 *
 * // 自定义内容
 * AppDialogState.showContent(
 *     title = "安全验证",
 *     content = { CaptchaInputContent(...) },
 *     options = AppDialogOptions(backgroundColor = Color.Black),
 * )
 * ```
 *
 * @author Joker.X
 */
@Stable
object AppDialogState {

    /**
     * 对话框配置。
     *
     * @param title 标题，为空时不展示
     * @param summary 内容摘要，为空时不展示
     * @param actions 操作按钮列表
     * @param wide 是否启用宽屏双列布局，横屏时标题摘要与按钮分列展示
     * @param dismissOnClickOutside 是否允许点击遮罩或返回键关闭
     * @param onDismissRequest 关闭回调，为空时不额外处理
     * @param input 输入框配置，非空时展示 COUI 单行输入对话框
     * @param content 自定义内容槽，非空时渲染在面板主体区域
     * @param options 外观配置，透传给 COUI 浮层对话框
     * @param destructive 确认操作是否为危险操作，为 true 时确认按钮使用错误色
     * @param list 列表对话框配置，非空时展示 COUI 列表对话框
     * @param loading 加载对话框配置，非空时展示 COUI 加载对话框
     * @param progress 进度对话框配置，非空时展示 COUI 进度对话框
     * @param security 安全确认对话框配置，非空时展示 COUI 安全确认对话框
     */
    data class Config(
        val title: String? = null,
        val summary: String? = null,
        val actions: List<AppDialogAction> = emptyList(),
        val wide: Boolean = false,
        val dismissOnClickOutside: Boolean = true,
        val onDismissRequest: (() -> Unit)? = null,
        val input: AppDialogInput? = null,
        val content: (@Composable () -> Unit)? = null,
        val options: AppDialogOptions = AppDialogOptions(),
        val destructive: Boolean = false,
        val list: AppDialogList? = null,
        val loading: AppDialogLoading? = null,
        val progress: AppDialogProgress? = null,
        val security: AppDialogSecurity? = null,
    )

    /** 宽屏双列布局使用的最大宽度。 */
    private val WideMaxWidth = 560.dp

    private val _config = MutableStateFlow<Config?>(null)

    /** 对外暴露的只读对话框配置。 */
    val config: StateFlow<Config?> = _config.asStateFlow()

    /** 输入框当前文本，由宿主读取并交给输入框展示。 */
    private val _inputValue = MutableStateFlow("")

    /** 对外暴露的只读输入框文本。 */
    val inputValue: StateFlow<String> = _inputValue.asStateFlow()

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
     * 展示对话框。
     *
     * @param title 标题，为空时不展示
     * @param summary 内容摘要，为空时不展示
     * @param actions 操作按钮列表
     * @param wide 是否启用宽屏双列布局
     * @param dismissOnClickOutside 是否允许点击遮罩或返回键关闭
     * @param onDismissRequest 关闭回调
     * @param options 外观配置
     */
    fun show(
        title: String? = null,
        summary: String? = null,
        actions: List<AppDialogAction> = emptyList(),
        wide: Boolean = false,
        dismissOnClickOutside: Boolean = true,
        onDismissRequest: (() -> Unit)? = null,
        options: AppDialogOptions = AppDialogOptions(),
    ) {
        _config.value = Config(
            title = title,
            summary = summary,
            actions = actions,
            wide = wide,
            dismissOnClickOutside = dismissOnClickOutside,
            onDismissRequest = onDismissRequest,
            options = options.copy(maxWidth = if (wide) WideMaxWidth else options.maxWidth),
        )
    }

    /**
     * 展示确认对话框。
     *
     * @param title 标题
     * @param summary 内容摘要，为空时不展示
     * @param confirmText 确定按钮文字
     * @param cancelText 取消按钮文字
     * @param destructive 确认操作是否为危险操作，为 true 时确认按钮使用错误色
     * @param dismissOnClickOutside 是否允许点击遮罩或返回键关闭
     * @param onConfirm 确定回调
     * @param onCancel 取消回调，为 null 时不展示取消按钮
     * @param options 外观配置
     */
    fun confirm(
        title: String = DefaultTitle,
        summary: String? = null,
        confirmText: String = DefaultConfirmText,
        cancelText: String = DefaultCancelText,
        destructive: Boolean = false,
        dismissOnClickOutside: Boolean = true,
        onConfirm: () -> Unit = {},
        onCancel: (() -> Unit)? = {},
        options: AppDialogOptions = AppDialogOptions(),
    ) {
        val actions = buildList {
            onCancel?.let { cancel ->
                add(
                    AppDialogAction(
                        text = cancelText,
                        onClick = {
                            hide()
                            cancel.invoke()
                        },
                    )
                )
            }
            add(
                AppDialogAction(
                    text = confirmText,
                    onClick = {
                        hide()
                        onConfirm.invoke()
                    },
                    isPrimary = true,
                )
            )
        }
        _config.value = Config(
            title = title,
            summary = summary,
            actions = actions,
            dismissOnClickOutside = dismissOnClickOutside,
            options = options,
            destructive = destructive,
        )
    }

    /**
     * 展示输入对话框。
     *
     * 输入框文本由 [AppDialogState] 统一持有，调用方无需在页面内维护输入状态。
     *
     * @param title 标题
     * @param summary 内容摘要，为空时不展示
     * @param label 输入框标签
     * @param initialValue 输入框初始文本
     * @param maxLength 最大输入长度
     * @param keyboardType 键盘类型
     * @param confirmText 确定按钮文字
     * @param cancelText 取消按钮文字
     * @param dismissOnClickOutside 是否允许点击遮罩或返回键关闭
     * @param onConfirm 确定回调，参数为当前输入文本
     * @param onCancel 取消回调，为 null 时不展示取消按钮
     * @param options 外观配置
     */
    fun input(
        title: String = DefaultTitle,
        summary: String? = null,
        label: String = "",
        initialValue: String = "",
        maxLength: Int = Int.MAX_VALUE,
        keyboardType: KeyboardType = KeyboardType.Text,
        confirmText: String = DefaultConfirmText,
        cancelText: String = DefaultCancelText,
        dismissOnClickOutside: Boolean = true,
        onConfirm: (String) -> Unit = {},
        onCancel: (() -> Unit)? = {},
        options: AppDialogOptions = AppDialogOptions(),
    ) {
        _inputValue.value = initialValue.take(maxLength)
        val actions = buildList {
            onCancel?.let { cancel ->
                add(
                    AppDialogAction(
                        text = cancelText,
                        onClick = {
                            hide()
                            cancel.invoke()
                        },
                    )
                )
            }
            add(
                AppDialogAction(
                    text = confirmText,
                    onClick = {
                        val value = _inputValue.value
                        hide()
                        onConfirm.invoke(value)
                    },
                    isPrimary = true,
                )
            )
        }
        _config.value = Config(
            title = title,
            summary = summary,
            actions = actions,
            dismissOnClickOutside = dismissOnClickOutside,
            input = AppDialogInput(
                label = label,
                maxLength = maxLength,
                keyboardType = keyboardType,
            ),
            options = options,
        )
    }

    /**
     * 展示自定义内容对话框。
     *
     * 通用弹窗入口：内容由调用方以组合函数形式提供，宿主负责渲染在统一弹窗容器内。
     *
     * @param content 自定义内容，渲染在弹窗标题下方
     * @param title 标题，为空时不展示
     * @param summary 内容摘要，为空时不展示
     * @param actions 操作按钮列表，为空时不展示按钮
     * @param wide 是否启用宽屏双列布局，自定义内容场景固定单列
     * @param dismissOnClickOutside 是否允许点击遮罩或返回键关闭
     * @param onDismissRequest 关闭回调，为空时不额外处理
     * @param options 外观配置
     */
    fun showContent(
        content: @Composable () -> Unit,
        title: String? = null,
        summary: String? = null,
        actions: List<AppDialogAction> = emptyList(),
        wide: Boolean = false,
        dismissOnClickOutside: Boolean = true,
        onDismissRequest: (() -> Unit)? = null,
        options: AppDialogOptions = AppDialogOptions(),
    ) {
        _config.value = Config(
            title = title,
            summary = summary,
            actions = actions,
            wide = wide,
            dismissOnClickOutside = dismissOnClickOutside,
            onDismissRequest = onDismissRequest,
            content = content,
            options = options.copy(maxWidth = if (wide) WideMaxWidth else options.maxWidth),
        )
    }

    /**
     * 展示列表对话框。
     *
     * 条目点击后先关闭对话框，再回调调用方；按钮区沿用 [actions] 的角色映射。
     *
     * @param items 条目列表
     * @param onItemClick 条目点击回调，参数为条目下标
     * @param title 标题，为空时不展示
     * @param summary 内容摘要，为空时不展示
     * @param actions 底部操作按钮列表，为空时不展示按钮
     * @param dismissOnClickOutside 是否允许点击遮罩或返回键关闭
     * @param onDismissRequest 关闭回调
     * @param options 外观配置
     */
    fun list(
        items: List<AppDialogListItem>,
        onItemClick: (Int) -> Unit,
        title: String? = null,
        summary: String? = null,
        actions: List<AppDialogAction> = emptyList(),
        dismissOnClickOutside: Boolean = true,
        onDismissRequest: (() -> Unit)? = null,
        options: AppDialogOptions = AppDialogOptions(),
    ) {
        _config.value = Config(
            title = title,
            summary = summary,
            actions = actions,
            dismissOnClickOutside = dismissOnClickOutside,
            onDismissRequest = onDismissRequest,
            options = options,
            list = AppDialogList(
                items = items,
                onItemClick = { index ->
                    hide()
                    onItemClick(index)
                },
            ),
        )
    }

    /**
     * 展示加载对话框。
     *
     * @param text 加载提示文案，为空时不展示
     * @param title 标题，为空时不展示
     * @param cancelText 取消按钮文字
     * @param onCancel 取消回调，为 null 时对话框不可取消
     * @param dismissOnClickOutside 是否允许点击遮罩或返回键关闭
     * @param options 外观配置
     */
    fun loading(
        text: String? = null,
        title: String? = null,
        cancelText: String = DefaultCancelText,
        onCancel: (() -> Unit)? = null,
        dismissOnClickOutside: Boolean = false,
        options: AppDialogOptions = AppDialogOptions(),
    ) {
        _config.value = Config(
            title = title,
            dismissOnClickOutside = dismissOnClickOutside,
            options = options,
            loading = AppDialogLoading(
                text = text,
                cancel = onCancel?.let { cancel ->
                    AppDialogAction(
                        text = cancelText,
                        onClick = {
                            hide()
                            cancel.invoke()
                        },
                    )
                },
            ),
        )
    }

    /**
     * 展示进度对话框。
     *
     * @param progress 进度值，取值限制在 [0f..1f]
     * @param title 标题，为空时不展示
     * @param summary 进度说明，为空时不展示
     * @param cancelText 取消按钮文字
     * @param onCancel 取消回调，为 null 时不展示取消按钮
     * @param dismissOnClickOutside 是否允许点击遮罩或返回键关闭
     * @param options 外观配置
     */
    fun progress(
        progress: Float,
        title: String? = null,
        summary: String? = null,
        cancelText: String = DefaultCancelText,
        onCancel: (() -> Unit)? = null,
        dismissOnClickOutside: Boolean = true,
        options: AppDialogOptions = AppDialogOptions(),
    ) {
        _config.value = Config(
            title = title,
            summary = summary,
            dismissOnClickOutside = dismissOnClickOutside,
            options = options,
            progress = AppDialogProgress(
                progress = progress.coerceIn(0f, 1f),
                cancel = onCancel?.let { cancel ->
                    AppDialogAction(
                        text = cancelText,
                        onClick = {
                            hide()
                            cancel.invoke()
                        },
                    )
                },
            ),
        )
    }

    /**
     * 展示安全确认对话框。
     *
     * @param onConfirm 确认回调，参数为「不再提醒」的勾选状态
     * @param onCancel 取消回调
     * @param title 标题，为空时不展示
     * @param summary 内容摘要，为空时不展示
     * @param statement 声明段落，为空时不展示
     * @param statementLinkText 声明中可点击的链接文案
     * @param onLinkClick 声明链接点击回调
     * @param checkboxText 「不再提醒」复选框文案，为空时不展示复选框
     * @param initialChecked 复选框初始状态
     * @param onCheckedChange 复选框状态变化回调
     * @param confirmText 确认按钮文字
     * @param cancelText 取消按钮文字
     * @param options 外观配置
     */
    fun security(
        onConfirm: (dontRemind: Boolean) -> Unit,
        onCancel: () -> Unit = {},
        title: String? = null,
        summary: String? = null,
        statement: String? = null,
        statementLinkText: String? = null,
        onLinkClick: (() -> Unit)? = null,
        checkboxText: String? = null,
        initialChecked: Boolean = false,
        onCheckedChange: ((Boolean) -> Unit)? = null,
        confirmText: String = DefaultConfirmText,
        cancelText: String = DefaultCancelText,
        options: AppDialogOptions = AppDialogOptions(),
    ) {
        _config.value = Config(
            title = title,
            summary = summary,
            options = options,
            security = AppDialogSecurity(
                statement = statement,
                statementLinkText = statementLinkText,
                onLinkClick = onLinkClick,
                checkboxText = checkboxText,
                initialChecked = initialChecked,
                onCheckedChange = onCheckedChange,
                confirmText = confirmText,
                cancelText = cancelText,
                onConfirm = onConfirm,
                onCancel = onCancel,
            ),
        )
    }

    /**
     * 更新输入框文本，超过最大长度时截断。
     *
     * @param value 新的输入文本
     */
    fun updateInputValue(value: String) {
        val maxLength = _config.value?.input?.maxLength ?: Int.MAX_VALUE
        _inputValue.value = value.take(maxLength)
    }

    /**
     * 隐藏对话框。
     */
    fun hide() {
        _config.value = null
    }

    /** 默认标题。 */
    private const val DefaultTitle = "提示"

    /** 默认确定按钮文字。 */
    const val DefaultConfirmText = "确定"

    /** 默认取消按钮文字。 */
    const val DefaultCancelText = "取消"
}
