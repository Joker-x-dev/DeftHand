// Copyright 2025, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalScrollBarApi::class)

package com.joker.defthand.feature.common.impl.view

import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.common.impl.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.LogoIcon
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.ShapeLarge
import com.joker.defthand.core.designsystem.theme.squircleShape
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.isInDarkTheme
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.adaptive.isLG
import com.joker.defthand.core.ui.adaptive.isMD
import com.joker.defthand.core.ui.component.appbar.BackButton
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.LocalTopBarBackgroundColor
import com.joker.defthand.core.ui.component.scaffold.LocalTopBarGlowActive
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import com.joker.defthand.feature.common.impl.component.blend.ColorBlendToken
import com.joker.defthand.feature.common.impl.component.effect.BgEffectBackground
import com.joker.defthand.feature.common.impl.component.pageContentPadding
import com.joker.defthand.feature.common.impl.component.pageScrollModifiers
import com.joker.defthand.feature.common.impl.component.rememberBlurBackdrop
import com.joker.defthand.feature.common.api.model.AboutLink
import com.joker.defthand.feature.common.impl.viewmodel.AboutViewModel
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.VerticalScrollBar
import io.github.suqi8.coui.kmp.basic.rememberScrollBarAdapter
import io.github.suqi8.coui.kmp.blur.BlendColorEntry
import io.github.suqi8.coui.kmp.blur.BlurDefaults
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.textureBlur
import io.github.suqi8.coui.kmp.interfaces.ExperimentalScrollBarApi
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 关于页面路由入口。
 *
 * @param viewModel Hilt 注入的关于页面 ViewModel
 */
@Composable
internal fun AboutRoute(
    viewModel: AboutViewModel = hiltViewModel(),
) {
    // 系统 URI 打开器负责执行外部链接跳转。
    val uriHandler = LocalUriHandler.current

    AboutScreen(
        developerLink = viewModel.developerLink,
        projectLinks = viewModel.projectLinks,
        resourceLinks = viewModel.resourceLinks,
        onDeveloperClick = { link -> uriHandler.openUri(link.url) },
        onProjectLinkClick = { link -> uriHandler.openUri(link.url) },
        onResourceLinkClick = { link -> uriHandler.openUri(link.url) },
    )
}

/**
 * 关于页面骨架。
 *
 * 页面顶部是 Logo 主视觉：顶部栏标题随 Logo 折叠进度淡入，Logo 与页面背景由内容层绘制，
 * 因此骨架使用自定义顶部栏承载返回按钮与标题，并把滚动连接交给内容列表统一注册。
 *
 * @param developerLink 开发者主页链接
 * @param projectLinks 项目地址链接
 * @param resourceLinks 相关链接
 * @param onDeveloperClick 开发者链接点击回调
 * @param onProjectLinkClick 项目链接点击回调
 * @param onResourceLinkClick 资源链接点击回调
 */
@Composable
internal fun AboutScreen(
    developerLink: AboutLink = AboutLink(
        title = "Joker.X",
        url = "https://github.com/Joker-x-dev",
        description = "joker.x.dev@gmail.com",
    ),
    projectLinks: List<AboutLink> = emptyList(),
    resourceLinks: List<AboutLink> = emptyList(),
    onDeveloperClick: (AboutLink) -> Unit = {},
    onProjectLinkClick: (AboutLink) -> Unit = {},
    onResourceLinkClick: (AboutLink) -> Unit = {},
) {
    // 顶部栏滚动行为控制器。
    val topAppBarScrollBehavior = COUIScrollBehavior()
    // 关于页面列表滚动状态。
    val lazyListState = rememberLazyListState()

    // 根据顶部 Logo 占位区域计算标题栏折叠进度。
    val scrollProgress by remember {
        derivedStateOf {
            when {
                lazyListState.firstVisibleItemIndex > 0 -> 1f

                else -> {
                    val spacer =
                        lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "logoSpacer" }
                    if (spacer != null && spacer.size > 0) {
                        (lazyListState.firstVisibleItemScrollOffset.toFloat() / spacer.size).coerceIn(
                            0f,
                            1f
                        )
                    } else {
                        0f
                    }
                }
            }
        }
    }

    AppScaffold(
        // Logo 主视觉占据页面顶部，标题栏只承担返回与淡入标题，不启用大标题。
        useLargeTopBar = false,
        // 凝光与标题淡化都由 Logo 折叠进度驱动，滚动连接交给内容列表，骨架不重复注册。
        nestedScrollInScaffold = false,
        scrollBehavior = topAppBarScrollBehavior,
        // Scaffold 的内边距交给内容层换算 Logo 占位与列表滚动内边距，内容可滚动到顶部栏下方。
        contentShouldConsumePadding = true,
        topBar = {
            SmallTopAppBar(
                title = stringResource(R.string.about_title),
                scrollBehavior = topAppBarScrollBehavior,
                // 凝光生效时顶栏透明，页面背景才能从栏后透出。
                color = LocalTopBarBackgroundColor.current,
                titleColor = AppColors.onSurface.copy(
                    alpha = ((scrollProgress - 0.35f) / 0.65f).coerceIn(0f, 1f),
                ),
                defaultWindowInsetsPadding = false,
                // 凝光自带栏底渐隐带，分隔线会与渐隐带叠成一道硬边。
                showDivider = !LocalTopBarGlowActive.current,
                navigationIcon = {
                    BackButton(
                        onClick = { navigateBack() },
                    )
                },
            )
        },
    ) { paddingValues ->
        AboutContent(
            developerLink = developerLink,
            projectLinks = projectLinks,
            resourceLinks = resourceLinks,
            onDeveloperClick = onDeveloperClick,
            onProjectLinkClick = onProjectLinkClick,
            onResourceLinkClick = onResourceLinkClick,
            padding = paddingValues,
            topAppBarScrollBehavior = topAppBarScrollBehavior,
            lazyListState = lazyListState,
            scrollProgressProvider = { scrollProgress },
        )
    }
}

/**
 * 关于页面业务内容。
 *
 * @param developerLink 开发者主页链接
 * @param projectLinks 项目地址链接
 * @param resourceLinks 相关链接
 * @param onDeveloperClick 开发者链接点击回调
 * @param onProjectLinkClick 项目链接点击回调
 * @param onResourceLinkClick 资源链接点击回调
 * @param padding 页面内容安全区内边距
 * @param topAppBarScrollBehavior 顶部栏滚动行为
 * @param lazyListState 页面列表滚动状态
 * @param scrollProgressProvider 提供顶部内容滚动进度
 */
@Composable
private fun AboutContent(
    developerLink: AboutLink,
    projectLinks: List<AboutLink>,
    resourceLinks: List<AboutLink>,
    onDeveloperClick: (AboutLink) -> Unit,
    onProjectLinkClick: (AboutLink) -> Unit,
    onResourceLinkClick: (AboutLink) -> Unit,
    padding: PaddingValues,
    topAppBarScrollBehavior: ScrollBehavior,
    lazyListState: LazyListState,
    scrollProgressProvider: () -> Float,
) {
    val appSettings = LocalAppSettings.current
    // 当前窗口是否满足平板布局断点。
    val isWideScreen = isMD() || isLG()

    // 内容区域背景图层。
    val backdrop = rememberBlurBackdrop()
    // 背景效果变体选择状态。
    var isOs3Effect by remember { mutableStateOf(true) }
    // 卡片纹理模糊半径。
    var blurRadius by remember { mutableFloatStateOf(60f) }
    // 卡片纹理噪声系数。
    var noiseCoefficient by remember { mutableFloatStateOf(BlurDefaults.NoiseCoefficient) }
    // 卡片纹理亮度系数。
    var brightness by remember { mutableFloatStateOf(0f) }
    // 卡片纹理对比度系数。
    var contrast by remember { mutableFloatStateOf(1f) }
    // 卡片纹理饱和度系数。
    var saturation by remember { mutableFloatStateOf(1f) }
    // 列表内容安全区内边距。
    val scrollPadding = pageContentPadding(
        padding,
        padding,
        isWideScreen,
        extraStart = if (isWideScreen) 0.dp else WindowInsets.displayCutout.asPaddingValues()
            .calculateLeftPadding(LayoutDirection.Ltr),
        extraEnd = WindowInsets.displayCutout.asPaddingValues()
            .calculateRightPadding(LayoutDirection.Ltr),
    )
    // 顶部 Logo 区域安全区内边距。
    val logoPadding = pageContentPadding(
        padding,
        padding,
        isWideScreen,
        extraTop = AboutConstants.LogoTopOffset,
        extraStart = if (isWideScreen) 0.dp else WindowInsets.displayCutout.asPaddingValues()
            .calculateLeftPadding(LayoutDirection.Ltr),
        extraEnd = WindowInsets.displayCutout.asPaddingValues()
            .calculateRightPadding(LayoutDirection.Ltr),
    )

    // 当前主题是否为深色模式。
    val isInDark = isInDarkTheme()
    // 动态背景开关状态。
    val dynamicBackground = remember { mutableStateOf(isRuntimeShaderSupported()) }
    // 全屏背景开关状态。
    val isFullScreenBackground = remember { mutableStateOf(true) }
    // 背景特效面板统一由全局底部面板宿主渲染：标题在组合期解析，内容直接读取页面状态。
    val backgroundEffectTitle = AppBottomSheetState.resolveString(R.string.about_background_effect)
    val openBackgroundEffectSheet: () -> Unit = {
        AppBottomSheetState.showContent(
            content = {
                LazyColumn {
                    item {
                        val effectVariantOptions = listOf("OS2", "OS3")
                        AppDropdownPreference(
                            title = stringResource(R.string.about_effect_variant),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_sparkles) },
                            items = effectVariantOptions,
                            selectedIndex = if (isOs3Effect) 1 else 0,
                            onSelectedIndexChange = { isOs3Effect = (it == 1) },
                        )

                        AppSwitchPreference(
                            title = stringResource(R.string.about_dynamic_background),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_wallpaper) },
                            checked = dynamicBackground.value,
                            onCheckedChange = {
                                dynamicBackground.value = it
                            },
                        )

                        AppSwitchPreference(
                            title = stringResource(R.string.about_fullscreen_background),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_arrows_maximize) },
                            checked = isFullScreenBackground.value,
                            onCheckedChange = {
                                isFullScreenBackground.value = it
                            },
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(sheetBottomSpace()))
                    }
                }
            },
            title = backgroundEffectTitle,
            options = AppSheetOptions(insideMargin = DpSize(0.dp, 0.dp)),
            onDismissRequest = { AppBottomSheetState.hide() },
        )
    }

    // 根据主题选择卡片混合颜色。
    val cardBlend =
        if (isInDark) ColorBlendToken.Overlay_Thin_Light else ColorBlendToken.Pured_Regular_Light
    // 根据主题选择 Logo 模糊混合颜色。
    val logoBlend = if (isInDark) ColorBlendToken.LogoBlend_Dark else ColorBlendToken.LogoBlend_Light

    // 品牌图标的圆角容器形状，跟随平滑圆角开关。
    val logoShape = squircleShape(RadiusExtraLarge)
    // 像素与 dp 的换算密度。
    val density = LocalDensity.current
    // 顶部 Logo 区域实际高度。
    var logoHeightDp by remember { mutableStateOf(300.dp) }

    BgEffectBackground(
        dynamicBackground = dynamicBackground.value,
        isOs3Effect = isOs3Effect,
        isFullSize = isFullScreenBackground.value,
        modifier = Modifier.fillMaxSize(),
        bgModifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
        alpha = { 1f - scrollProgressProvider() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = logoPadding.calculateTopPadding() + 52.dp,
                    start = logoPadding.calculateLeftPadding(LayoutDirection.Ltr),
                    end = logoPadding.calculateRightPadding(LayoutDirection.Ltr),
                )
                .onSizeChanged { size ->
                    with(density) { logoHeightDp = size.height.toDp() }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(AboutConstants.LogoContainerSize)
                    .graphicsLayer {
                        val iconProgress =
                            ((scrollProgressProvider() - 0.35f) / 0.15f).coerceIn(0f, 1f)
                        clip = true
                        shape = logoShape
                        alpha = 1 - iconProgress
                        scaleX = 1 - (iconProgress * 0.05f)
                        scaleY = 1 - (iconProgress * 0.05f)
                    }
                    .background(COUITheme.colorScheme.surface),
            ) {
                LogoIcon(size = AboutConstants.LogoContainerSize)
            }
            AppText(
                modifier = Modifier
                    .padding(top = AboutConstants.ProjectNameTopPadding, bottom = AboutConstants.ProjectNameBottomPadding)
                    .graphicsLayer {
                        val projectNameProgress =
                            ((scrollProgressProvider() - 0.20f) / 0.15f).coerceIn(0f, 1f)
                        alpha = 1 - projectNameProgress
                        scaleX = 1 - (projectNameProgress * 0.05f)
                        scaleY = 1 - (projectNameProgress * 0.05f)
                    }
                    .then(
                        if (backdrop != null) {
                            Modifier
                                .textureBlur(
                                    backdrop = backdrop,
                                    shape = ShapeLarge,
                                    blurRadius = 150f,
                                    noiseCoefficient = noiseCoefficient,
                                    colors = BlurDefaults.blurColors(
                                        blendColors = logoBlend,
                                    ),
                                    contentBlendMode = ComposeBlendMode.DstIn,
                                )
                        } else {
                            Modifier
                        },
                    ),
                text = stringResource(CoreRes.string.app_name),
                color = AppColors.onBackground,
                fontWeight = FontWeight.Bold,
                style = AppTextStyles.body1.copy(fontSize = AppTextStyles.headline1.fontSize),
            )
            AppText(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val versionCodeProgress =
                            ((scrollProgressProvider() - 0.05f) / 0.15f).coerceIn(0f, 1f)
                        alpha = 1 - versionCodeProgress
                        scaleX = 1 - (versionCodeProgress * 0.05f)
                        scaleY = 1 - (versionCodeProgress * 0.05f)
                    },
                color = AppColors.onSurfaceVariantSummary,
                text = "v" + AppRuntimeContext.currentVersionName() + " (" + AppRuntimeContext.currentVersionCode() + ")",
                style = AppTextStyles.body1.copy(fontSize = AppTextStyles.footnote1.fontSize),
                textAlign = TextAlign.Center,
            )
        }

        // Scrollable content
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .pageScrollModifiers(
                    appSettings.enableScrollEndHaptic,
                    true,
                    topAppBarScrollBehavior,
                ),
            contentPadding = PaddingValues(
                top = scrollPadding.calculateTopPadding(),
                // 水平基准与其它页面统一：列表提供 12dp，区块标题再叠加 PreferenceCategory 内边距，
                // 使标题与卡片内容对齐；卡片本身不再自带水平内边距。
                start = scrollPadding.calculateLeftPadding(LayoutDirection.Ltr) + SpaceHorizontalMedium,
                end = scrollPadding.calculateRightPadding(LayoutDirection.Ltr) + SpaceHorizontalMedium,
                bottom = scrollPadding.calculateBottomPadding(),
            ),
            // 分组内部间距由分类标题提供，组间间距由列表提供。
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            // Transparent spacer matching logo height
            item(key = "logoSpacer") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(
                            logoHeightDp + AboutConstants.LogoSpacerExtraHeight + logoPadding.calculateTopPadding() - scrollPadding.calculateTopPadding() + AboutConstants.LogoSpacerBottomOffset,
                        )
                        .pointerInput(Unit) {
                            detectTapGestures {
                                openBackgroundEffectSheet()
                            }
                        },
                    contentAlignment = Alignment.TopCenter,
                    content = { },
                )
            }

            animatedPageItem(key = "about-app-info") {
                // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
                Card(
                    modifier = Modifier
                        .then(
                            aboutCardBlur(
                                backdrop,
                                cardBlend,
                                blurRadius,
                                noiseCoefficient,
                                brightness,
                                contrast,
                                saturation
                            )
                        ),
                    colors = aboutCardColors(backdrop),
                ) {
                    AppListGroup {
                        item(key = "about-app-name") {
                            AboutInfoRow(
                                title = stringResource(R.string.about_app_name),
                                value = stringResource(CoreRes.string.app_name),
                            )
                        }
                        item(key = "about-version-name") {
                            AboutInfoRow(
                                title = stringResource(R.string.about_version_name),
                                value = AppRuntimeContext.currentVersionName(),
                            )
                        }
                        item(key = "about-version-code") {
                            AboutInfoRow(
                                title = stringResource(R.string.about_version_code),
                                value = AppRuntimeContext.currentVersionCode().toString(),
                            )
                        }
                    }
                }
            }
            animatedPageItem(key = "about-developer") {
                AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                    AppPreferenceCategory(title = stringResource(R.string.about_developer))
                    // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
                    Card(
                        modifier = Modifier
                            .then(
                                aboutCardBlur(
                                    backdrop,
                                    cardBlend,
                                    blurRadius,
                                    noiseCoefficient,
                                    brightness,
                                    contrast,
                                    saturation
                                )
                            ),
                        colors = aboutCardColors(backdrop),
                    ) {
                        AppListGroup {
                            item(key = "about-developer") {
                                AppArrowPreference(
                                    title = developerLink.titleResId?.let { stringResource(it) } ?: developerLink.title,
                                    summary = developerLink.description?.takeIf { it.isNotBlank() },
                                    startAction = {
                                        Image(
                                            painter = painterResource(R.drawable.ic_avatar),
                                            contentDescription = "Joker.X",
                                            modifier = Modifier
                                                .size(AboutConstants.AvatarSize)
                                                .clip(CircleShape),
                                        )
                                    },
                                    onClick = { onDeveloperClick(developerLink) },
                                )
                            }
                        }
                    }
                }
            }
            animatedPageItem(key = "about-project") {
                AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                    AppPreferenceCategory(title = stringResource(R.string.about_project_links))
                    // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
                    Card(
                        modifier = Modifier
                            .then(
                                aboutCardBlur(
                                    backdrop,
                                    cardBlend,
                                    blurRadius,
                                    noiseCoefficient,
                                    brightness,
                                    contrast,
                                    saturation
                                )
                            ),
                        colors = aboutCardColors(backdrop),
                    ) {
                        AppListGroup {
                            projectLinks.forEach { link ->
                                item(key = link.url) {
                                    AppArrowPreference(
                                        title = link.titleResId?.let { stringResource(it) } ?: link.title,
                                        startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_external_link) },
                                        summary = link.description?.takeIf { it.isNotBlank() },
                                        onClick = { onProjectLinkClick(link) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            animatedPageItem(key = "about-resources") {
                AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                    AppPreferenceCategory(title = stringResource(R.string.about_related_links))
                    // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
                    Card(
                        modifier = Modifier
                            .then(
                                aboutCardBlur(
                                    backdrop,
                                    cardBlend,
                                    blurRadius,
                                    noiseCoefficient,
                                    brightness,
                                    contrast,
                                    saturation
                                )
                            ),
                        colors = aboutCardColors(backdrop),
                    ) {
                        AppListGroup {
                            resourceLinks.forEach { link ->
                                item(key = link.url) {
                                    AppArrowPreference(
                                        title = link.titleResId?.let { stringResource(it) } ?: link.title,
                                        startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_link) },
                                        onClick = { onResourceLinkClick(link) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "about-copyright") {
                AppText(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 0.dp),
                    text = stringResource(R.string.about_copyright, stringResource(CoreRes.string.app_name)),
                    color = AppColors.onSurfaceVariantSummary,
                    style = AppTextStyles.body1.copy(fontSize = AppTextStyles.body2.fontSize),
                    textAlign = TextAlign.Center,
                )
            }
            item(key = "about-bottom-spacer") {
                Spacer(modifier = Modifier.height(SpaceVerticalMedium))
            }
        }
        VerticalScrollBar(
            adapter = rememberScrollBarAdapter(lazyListState),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
            trackPadding = scrollPadding,
        )
    }
}

/**
 * 应用信息单行展示组件。
 *
 * @param title 信息名称
 * @param value 信息值
 */
@Composable
private fun AboutInfoRow(
    title: String,
    value: String,
) {
    AppBasicComponent(
        title = title,
        endActions = {
            AppText(text = value, level = AppTextLevel.CAPTION, color = AppColors.onSurfaceSecondary)
        },
    )
}

/**
 * 计算关于页面卡片的背景模糊效果。
 *
 * @param backdrop 页面背景图层
 * @param cardBlend 卡片混合颜色
 * @param blurRadius 模糊半径
 * @param noiseCoefficient 模糊噪声系数
 * @param brightness 亮度调整值
 * @param contrast 对比度调整值
 * @param saturation 饱和度调整值
 * @return 卡片背景模糊 Modifier
 */
@Composable
private fun aboutCardBlur(
    backdrop: io.github.suqi8.coui.kmp.blur.LayerBackdrop?,
    cardBlend: List<BlendColorEntry>,
    blurRadius: Float,
    noiseCoefficient: Float,
    brightness: Float,
    contrast: Float,
    saturation: Float,
): Modifier = if (backdrop != null) {
    Modifier.textureBlur(
        backdrop = backdrop,
        shape = ShapeLarge,
        blurRadius = blurRadius,
        noiseCoefficient = noiseCoefficient,
        colors = BlurDefaults.blurColors(
            blendColors = cardBlend,
            brightness = brightness,
            contrast = contrast,
            saturation = saturation,
        ),
    )
} else {
    Modifier
}

/**
 * 提供关于页面卡片颜色。
 *
 * @param backdrop 页面背景图层
 * @return 卡片颜色配置
 */
@Composable
private fun aboutCardColors(
    backdrop: io.github.suqi8.coui.kmp.blur.LayerBackdrop?,
) = CardDefaults.defaultColors(
    if (backdrop != null) Color.Transparent else AppColors.surfaceContainer,
    Color.Transparent,
)


/**
 * 关于页面尺寸与间距常量。
 */
private object AboutConstants {
    /**
     * Logo 容器尺寸。
     */
    val LogoContainerSize = 88.dp

    /**
     * 头像尺寸。
     */
    val AvatarSize = 36.dp

    /**
     * Logo 区域顶部偏移。
     */
    val LogoTopOffset = 40.dp

    /**
     * 列表 Logo 占位高度增量。
     */
    val LogoSpacerExtraHeight = 52.dp

    /**
     * 列表 Logo 占位底部偏移。
     */
    val LogoSpacerBottomOffset = 126.dp

    /**
     * 项目名文字顶部内边距。
     */
    val ProjectNameTopPadding = 12.dp

    /**
     * 项目名文字底部内边距。
     */
    val ProjectNameBottomPadding = 5.dp
}

/**
 * 关于页面浅色预览。
 */
@ScreenPreview
@Composable
private fun AboutScreenPreview() {
    AppTheme {
        AboutScreen(
            developerLink = AboutLink(
                title = "Joker.X",
                url = "https://github.com/Joker-x-dev",
                description = "joker.x.dev@gmail.com",
            ),
            projectLinks = listOf(
                AboutLink("GitHub", "https://github.com/Joker-x-dev/DeftHand"),
                AboutLink("Gitee", "https://gitee.com/Joker-x-dev/DeftHand"),
            ),
            resourceLinks = listOf(
                AboutLink("快速开发框架", "https://compose.dusksnow.top", "compose.dusksnow.top"),
            ),
        )
    }
}

/**
 * 关于页面深色预览。
 */
@ScreenPreviewDark
@Composable
private fun AboutScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AboutScreen(
            developerLink = AboutLink(
                title = "Joker.X",
                url = "https://github.com/Joker-x-dev",
                description = "joker.x.dev@gmail.com",
            ),
            projectLinks = listOf(
                AboutLink("GitHub", "https://github.com/Joker-x-dev/DeftHand"),
                AboutLink("Gitee", "https://gitee.com/Joker-x-dev/DeftHand"),
            ),
            resourceLinks = listOf(
                AboutLink("快速开发框架", "https://compose.dusksnow.top", "compose.dusksnow.top"),
            ),
        )
    }
}
