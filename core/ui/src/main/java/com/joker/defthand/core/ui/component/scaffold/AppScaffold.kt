package com.joker.defthand.core.ui.component.scaffold

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.appbar.BackButton
import com.joker.defthand.core.ui.component.search.AppToolbarSearchLayout
import com.joker.defthand.core.ui.component.search.AppToolbarSearchState
import com.joker.defthand.core.ui.component.search.appToolbarSearchItem
import com.joker.defthand.core.ui.component.text.AppText
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.SnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.basic.TopAppBar
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.TopAppBarGlow
import io.github.suqi8.coui.kmp.blur.TopAppBarGlowDefaults
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 当前页面共享的 COUI 顶部栏滚动行为。
 */
internal val LocalCOUIScrollBehavior = compositionLocalOf<ScrollBehavior?> { null }

/**
 * 底部安全区高度。
 *
 * 由 [AppScaffold] 统一提供，页面内容需要为系统导航条或小白条预留高度时读取该值，
 * 避免各页面重复查询 WindowInsets。沉浸式页面可通过 [bottomSafeArea] 关闭服务。
 */
val LocalBottomSafeArea = compositionLocalOf { 0.dp }

/**
 * 顶部栏当前实际背景色。
 *
 * 凝光生效时为透明，使顶部栏下方的模糊层可以透出；否则为顶部栏表面色。
 * [AppScaffold] 的 [topBarBottomContent] 中承载标签栏等自绘组件时，应读取该值作为背景色，
 * 避免默认背景色遮蔽顶部栏凝光效果。
 */
val LocalTopBarBackgroundColor = compositionLocalOf { Color.Unspecified }

/**
 * 顶部栏凝光是否生效。
 *
 * 自绘顶部栏据此关闭分隔线等与凝光冲突的装饰，保持与 COUI [TopAppBar] 一致的观感。
 */
val LocalTopBarGlowActive = compositionLocalOf { false }

/**
 * 读取当前页面底部安全区高度。
 *
 * 在 [AppScaffold] 的内容中使用，返回系统导航条或小白条占用的高度。
 *
 * @return 底部安全区高度，页面声明不处理底部安全区时返回 0
 */
@Composable
fun bottomSafeArea(): Dp = LocalBottomSafeArea.current

/**
 * 应用通用 COUI 页面骨架。
 *
 * 组件统一承载顶部栏、页面背景、系统栏 Insets、Snackbar、底部栏和浮动操作区域，
 * 并根据应用设置提供顶部栏凝光与顶部栏滚动联动能力。
 *
 * @param modifier 页面骨架根容器修饰符。
 * @param title 顶部栏标题资源 ID；与 [titleText] 同时提供时优先使用 [titleText]。
 * @param titleText 顶部栏运行时标题；为空时不显示标题文本。
 * @param subtitle 顶部栏副标题；为空时不显示副标题文本。
 * @param topBarBottomContent 顶部栏标题区域下方的附加内容，随顶部栏一起折叠，常用于承载标签栏。
 * @param topBarActions 顶部栏右侧操作区域。
 * @param showBackIcon 是否显示统一返回按钮。
 * @param onBackClick 返回按钮点击回调。
 * @param snackbarHostState Snackbar 状态，用于承载页面消息。
 * @param backgroundColor 页面背景色；使用 [Color.Unspecified] 时跟随 COUI 表面色。
 * @param bottomBar 页面底部栏内容。
 * @param floatingActionButton 页面浮动操作按钮内容。
 * @param topBar 自定义顶部栏；不为空时替代默认 COUI [TopAppBar]。
 * @param toolbarSearchState 顶部栏工具栏搜索状态；非空时配合 [toolbarSearchBar] 启用工具栏搜索。
 * @param toolbarSearchBar 顶部栏工具栏搜索输入框内容，通常为 `AppToolbarSearchBar`。
 * @param useLargeTopBar 是否启用大标题顶部栏和默认滚动行为。
 * @param blurEnabled 是否允许顶部栏使用凝光效果；最终状态仍受应用设置和运行时 Shader 能力影响。
 * @param blurProgress 顶部栏凝光进度，取值范围会限制在 [0f..1f]。
 * @param topBarColor 顶部栏非模糊状态下的背景色；为空时跟随 COUI 表面色。
 * @param topBarDefaultWindowInsetsPadding 顶部栏是否自动应用默认窗口 Insets。
 * @param scrollBehavior 顶部栏滚动行为；为空时根据 [useLargeTopBar] 创建默认行为。
 * @param nestedScrollInScaffold 是否在页面根容器注册顶部栏嵌套滚动连接。
 * @param contentWindowInsets 页面内容使用的窗口 Insets，默认合并系统栏和显示缺口 Insets。
 * @param contentShouldConsumePadding 内容是否自行消费 Scaffold 传入的 [PaddingValues]。
 * @param bottomSafeArea 是否向内容提供底部安全区高度。
 *   顶级页签页面的底部安全区由底部导航栏承担，应传 false；普通二级页保持默认 true。
 * @param content 页面内容，始终接收 Scaffold 计算出的 [PaddingValues]。
 */
@Composable
fun AppScaffold(
    modifier: Modifier = Modifier,
    title: Int? = null,
    titleText: String? = null,
    subtitle: String = "",
    topBarBottomContent: @Composable () -> Unit = {},
    topBarActions: @Composable RowScope.() -> Unit = {},
    /** 顶部栏左侧图标；非空时替代默认回退按钮，用于侧边栏入口等场景。 */
    navigationIcon: (@Composable () -> Unit)? = null,
    showBackIcon: Boolean = true,
    onBackClick: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    backgroundColor: Color = Color.Unspecified,
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    topBar: @Composable (() -> Unit)? = null,
    toolbarSearchState: AppToolbarSearchState? = null,
    toolbarSearchBar: (@Composable () -> Unit)? = null,
    useLargeTopBar: Boolean = true,
    blurEnabled: Boolean = true,
    blurProgress: Float = 1f,
    topBarColor: Color? = null,
    topBarDefaultWindowInsetsPadding: Boolean = true,
    scrollBehavior: ScrollBehavior? = null,
    nestedScrollInScaffold: Boolean = true,
    contentWindowInsets: WindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
    contentShouldConsumePadding: Boolean = false,
    bottomSafeArea: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    val appSettings = LocalAppSettings.current
    // 标题资源和运行时标题统一解析为顶部栏最终显示文本。
    val titleValue = titleText ?: title?.let { stringResource(it) }.orEmpty()
    // 大标题页面默认启用 COUI 滚动行为，普通标题页面保持无滚动行为。
    val resolvedScrollBehavior = scrollBehavior ?: if (useLargeTopBar) COUIScrollBehavior() else null
    val scaffoldModifier = if (nestedScrollInScaffold && resolvedScrollBehavior != null) {
        modifier.nestedScroll(resolvedScrollBehavior.nestedScrollConnection)
    } else {
        modifier
    }
    // 页面默认背景和顶部栏颜色均来自当前 COUI 主题表面色。
    val surfaceColor = COUITheme.colorScheme.backgroundWithCard
    val resolvedBackgroundColor = if (backgroundColor == Color.Unspecified) {
        surfaceColor
    } else {
        backgroundColor
    }
    // 页面内容录制层：不透明底色由捕获层补齐，屏幕与捕获共用一次内容录制；Shader 不可用时为空。
    val backdrop: LayerBackdrop? = if (isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = resolvedBackgroundColor)
    } else {
        null
    }
    // 凝光效果同时受组件参数、应用设置和进度范围约束。
    val resolvedBlurProgress = if (blurEnabled && appSettings.enableBlur) blurProgress.coerceIn(0f, 1f) else 0f
    val blurActive = resolvedBlurProgress > 0f && backdrop != null
    // 凝光显现进度在绘制阶段读取：有滚动行为时跟随其偏移，无滚动行为时按阈值把进度换算成滚动距离，
    // 滚动帧不再触发顶栏重组。
    val density = LocalDensity.current
    val glowScrollOffsetPx: () -> Float = {
        if (blurActive) {
            resolvedScrollBehavior?.state?.glowScrollOffsetPx
                ?: with(density) {
                    TopAppBarGlowDefaults.AlphaScrollThreshold.toPx() * resolvedBlurProgress
                }
        } else {
            0f
        }
    }
    val resolvedTopBarColor = topBarColor ?: surfaceColor
    // 底部安全区高度由应用设置与页面声明共同决定，关闭时不向内容提供高度。
    val resolvedBottomSafeArea = if (bottomSafeArea) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else {
        0.dp
    }
    CompositionLocalProvider(
        LocalCOUIScrollBehavior provides resolvedScrollBehavior,
        LocalBottomSafeArea provides resolvedBottomSafeArea,
        // 顶部栏底部内容读取该背景色，凝光生效时透明以透出模糊层。
        LocalTopBarBackgroundColor provides if (blurActive) Color.Transparent else resolvedTopBarColor,
        // 录制层同时提供给顶部栏与底部栏：两者都在录制范围之外，可以安全采样页面内容。
        LocalPageBackdrop provides backdrop,
        LocalTopBarGlowActive provides blurActive,
    ) {
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = resolvedBackgroundColor,
            contentWindowInsets = contentWindowInsets,
            topBar = {
                val customTopBar = topBar
                val searchState = toolbarSearchState
                val searchBar = toolbarSearchBar
                // 工具栏搜索启用时，搜索框从顶栏搜索图标展开并浮动在顶栏上方。
                val topBarContent: @Composable () -> Unit = {
                    if (customTopBar != null) {
                        if (blurActive && backdrop != null) {
                            // 凝光垫底、自定义内容在上：凝光先绘制，标题与按钮才能压在模糊层之上。
                            CustomTopBarGlow(
                                backdrop = backdrop,
                                scrollOffsetPx = glowScrollOffsetPx,
                                isDark = COUITheme.colorScheme.isDark,
                                baseColor = resolvedBackgroundColor,
                                topBar = customTopBar,
                            )
                        } else {
                            // 无模糊能力或应用关闭模糊：回退为不透明顶栏，避免内容穿透到栏上。
                            Box(modifier = Modifier.background(resolvedTopBarColor)) {
                                customTopBar()
                            }
                        }
                    } else if (titleValue.isNotEmpty() || subtitle.isNotEmpty() || showBackIcon) {
                        // 工具栏搜索展开时标题与大标题同步淡出，副标题保持显示。
                        val resolvedTitleColor = if (searchState != null) {
                            COUITheme.colorScheme.labelPrimary.copy(
                                alpha = COUITheme.colorScheme.labelPrimary.alpha * searchState.toolbarTitleAlpha,
                            )
                        } else {
                            COUITheme.colorScheme.labelPrimary
                        }
                        TopAppBar(
                            title = titleValue,
                            largeTitle = titleValue,
                            subtitle = subtitle,
                            color = if (blurActive) Color.Transparent else resolvedTopBarColor,
                            titleColor = resolvedTitleColor,
                            largeTitleColor = resolvedTitleColor,
                            navigationIcon = {
                                Box(
                                    modifier = if (searchState != null) {
                                        Modifier.appToolbarSearchItem(searchState)
                                    } else {
                                        Modifier
                                    },
                                ) {
                                    when {
                                        // 显式传入的图标优先，未被传入时回退到默认回退按钮。
                                        navigationIcon != null -> navigationIcon()
                                        showBackIcon -> BackButton(onClick = onBackClick)
                                    }
                                }
                            },
                            actions = topBarActions,
                            scrollBehavior = resolvedScrollBehavior,
                            defaultWindowInsetsPadding = topBarDefaultWindowInsetsPadding,
                            bottomContent = topBarBottomContent,
                            glow = if (blurActive && backdrop != null) {
                                {
                                    TopAppBarGlow(
                                        backdrop = backdrop,
                                        scrollOffsetPx = glowScrollOffsetPx,
                                        isDark = COUITheme.colorScheme.isDark,
                                        baseColor = resolvedBackgroundColor,
                                        enabled = resolvedBlurProgress > 0f,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
                if (searchState != null && searchBar != null) {
                    AppToolbarSearchLayout(
                        state = searchState,
                        applyStatusBarPadding = topBarDefaultWindowInsetsPadding,
                        searchBar = searchBar,
                        topBar = topBarContent,
                    )
                } else {
                    topBarContent()
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = bottomBar,
            floatingActionButton = floatingActionButton,
        ) { paddingValues ->
            // 根容器默认消费 Insets，显式交给内容时保留原始 PaddingValues。
            val bodyModifier = Modifier
                .fillMaxSize()
                .background(resolvedBackgroundColor)
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .then(if (contentShouldConsumePadding) Modifier else Modifier.padding(paddingValues))
            Box(modifier = bodyModifier) {
                ProvidePageMaterial(backdrop) {
                    content(paddingValues)
                }
            }
        }
    }
}

/**
 * 自定义顶部栏的凝光容器。
 *
 * 凝光作为顶栏背景先绘制，自定义内容随后叠在其上，避免模糊层盖住标题与按钮；
 * 凝光向栏底额外延伸 [TopAppBarGlowDefaults.ExtraHeight]，让渐隐带落在页面内容上，
 * 延伸部分不参与顶栏高度测量，页面内容避让仍以自定义顶栏的实际高度为准。
 *
 * @param backdrop 页面内容录制层
 * @param scrollOffsetPx 凝光显现进度换算出的滚动偏移，单位像素
 * @param isDark 是否深色主题
 * @param baseColor 凝光渐变底色，取顶部栏表面色
 * @param topBar 自定义顶部栏内容
 */
@Composable
private fun CustomTopBarGlow(
    backdrop: LayerBackdrop,
    scrollOffsetPx: () -> Float,
    isDark: Boolean,
    baseColor: Color,
    topBar: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box(Modifier.layoutId(CustomTopBarGlowSlot)) {
                TopAppBarGlow(
                    backdrop = backdrop,
                    scrollOffsetPx = scrollOffsetPx,
                    isDark = isDark,
                    baseColor = baseColor,
                    enabled = true,
                )
            }
            Box(Modifier.layoutId(CustomTopBarContentSlot)) { topBar() }
        },
    ) { measurables, constraints ->
        // 顶栏高度由自定义内容决定，凝光按同一宽度测量并向下多出一段渐隐带。
        val barPlaceable = measurables.first { it.layoutId == CustomTopBarContentSlot }
            .measure(constraints)
        val glowPlaceable = measurables.first { it.layoutId == CustomTopBarGlowSlot }
            .measure(
                Constraints.fixed(
                    width = constraints.maxWidth,
                    height = barPlaceable.height + TopAppBarGlowDefaults.ExtraHeight.roundToPx(),
                ),
            )
        layout(constraints.maxWidth, barPlaceable.height) {
            glowPlaceable.place(0, 0)
            barPlaceable.place(0, 0)
        }
    }
}

/** 自定义顶部栏凝光层的布局标识。 */
private const val CustomTopBarGlowSlot = "appScaffoldTopBarGlow"

/** 自定义顶部栏内容的布局标识。 */
private const val CustomTopBarContentSlot = "appScaffoldTopBarContent"

/**
 * 页面骨架预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppScaffoldPreview() {
    AppTheme {
        AppScaffold(titleText = "页面标题") { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                AppText(text = "页面内容")
            }
        }
    }
}

/**
 * 自定义顶部栏页面骨架预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppScaffoldCustomTopBarPreview() {
    AppTheme {
        AppScaffold(
            showBackIcon = false,
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    AppText(text = "自定义顶部栏")
                }
            },
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                AppText(text = "页面内容")
            }
        }
    }
}
