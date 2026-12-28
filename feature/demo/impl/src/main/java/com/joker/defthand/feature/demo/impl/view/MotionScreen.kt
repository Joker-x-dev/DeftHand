package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.SizeChatImageThumbnailHeight
import com.joker.defthand.core.designsystem.theme.SizePreviewHeight
import com.joker.defthand.core.designsystem.theme.SizeTopBarControl
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.navigation.AppNavigationSlowMotion
import com.joker.defthand.core.navigation.AppPageTransition
import com.joker.defthand.core.navigation.appNavSharedElement
import com.joker.defthand.core.navigation.appNavSource
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.card.rememberListNavigation
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.feature.demo.api.navigation.DemoNavigator
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes
import com.joker.defthand.feature.demo.impl.navigation.demoSource
import com.joker.defthand.feature.demo.impl.navigation.sourceKey
import com.joker.defthand.feature.demo.impl.viewmodel.MotionViewModel
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 注入转场演示的路由参数。
 * @param key 当前导航条目
 * @param viewModel 页面状态
 */
@Composable
fun MotionRoute(
    key: DemoRoutes.Motion,
    viewModel: MotionViewModel = hiltViewModel<MotionViewModel, MotionViewModel.Factory>(
        creationCallback = { it.create(key) },
    ),
) {
    MotionScreen(viewModel.motion)
}

/**
 * 获取预设对应的标题。
 * @return 标题资源
 */
private fun AppPageTransition.title(): Int = when (this) {
    AppPageTransition.DesktopVertical -> R.string.motion_desktopvertical
    AppPageTransition.CardLift -> R.string.motion_cardlift
    AppPageTransition.Zoom -> R.string.motion_zoom
    AppPageTransition.ContainerTransform -> R.string.motion_containertransform
    AppPageTransition.DepthPush -> R.string.motion_depthpush
    AppPageTransition.BottomPush -> R.string.motion_bottompush
    AppPageTransition.BlurFade -> R.string.motion_blurfade
    AppPageTransition.Push -> R.string.motion_push
    AppPageTransition.Modal -> R.string.motion_modal
    AppPageTransition.Cover -> R.string.motion_cover
    AppPageTransition.SharedAxisX -> R.string.motion_sharedaxisx
    AppPageTransition.SharedAxisY -> R.string.motion_sharedaxisy
    AppPageTransition.SharedAxisZ -> R.string.motion_sharedaxisz
    AppPageTransition.FadeThrough -> R.string.motion_fadethrough
    AppPageTransition.Fade -> R.string.motion_fade
}

/**
 * 展示转场列表或详情的统一页面骨架。
 * @param motion 当前转场及入口
 */
@Composable
private fun MotionScreen(motion: DemoRoutes.Motion) {
    val transition = motion.transition
    var slow by rememberSaveable { mutableStateOf(false) }
    if (transition == null) AppNavigationSlowMotion(slow)
    AppScaffold(
        titleText = stringResource(transition?.title() ?: R.string.motion_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { padding ->
        MotionContent(padding, motion, slow) { slow = it }
    }
}

/**
 * 通过相同的详情布局对比不同页面转场。
 * @param padding 页面安全边距
 * @param motion 当前转场及入口
 * @param slow 是否慢放
 * @param onSlowChange 慢放切换事件
 */
@Composable
private fun MotionContent(
    padding: PaddingValues,
    motion: DemoRoutes.Motion,
    slow: Boolean,
    onSlowChange: (Boolean) -> Unit,
) {
    val transition = motion.transition
    MiuixPageLazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
        if (transition == null) {
            item(key = "speed") {
                AppCard {
                    AppSwitchPreference(
                        title = stringResource(R.string.motion_slow),
                        checked = slow,
                        onCheckedChange = onSlowChange,
                    )
                }
            }
            animatedPageItem(key = "standard-rows") { StandardNavigationRows() }
            animatedPageItem(key = "standard-card") {
                AppCard(containerTransform = true, onClick = DemoNavigator::toFormGuide) {
                    AppBasicComponent(
                        title = stringResource(R.string.guide_form),
                        summary = stringResource(R.string.motion_card_example),
                    )
                }
            }
            item(key = "desktop") {
                PresetGroup(stringResource(R.string.motion_desktop), AppPageTransition.DesktopVertical)
            }
            item(key = "cards") {
                AppPreferenceCategory(title = stringResource(R.string.motion_cards))
            }
            AppPageTransition.entries.forEach { preset ->
                val source = preset.demoSource ?: return@forEach
                item(key = source) {
                    AppCard(
                        modifier = Modifier.appNavSource(source, RadiusExtraLarge, AppColors.surfaceContainer),
                    ) {
                        AppArrowPreference(
                            title = stringResource(preset.title()),
                            startAction = {
                                MotionCover(
                                    Modifier.width(SizeChatImageThumbnailHeight).height(SizeTopBarControl),
                                    preset,
                                    source,
                                )
                            },
                            onClick = { DemoNavigator.toMotion(preset) },
                        )
                    }
                }
            }
            item(key = "list-expand") { MotionListItems() }
            item(key = "mochi") {
                PresetGroup("Mochi", AppPageTransition.DepthPush, AppPageTransition.BottomPush, AppPageTransition.BlurFade)
            }
            item(key = "ios") {
                PresetGroup("iOS", AppPageTransition.Push, AppPageTransition.Modal, AppPageTransition.Cover)
            }
            item(key = "material") {
                PresetGroup(
                    "Material 3",
                    AppPageTransition.SharedAxisX,
                    AppPageTransition.SharedAxisY,
                    AppPageTransition.SharedAxisZ,
                    AppPageTransition.FadeThrough,
                    AppPageTransition.Fade,
                )
            }
            item(key = "grid") { MotionGrid() }
        } else {
            item(key = "detail") {
                AppCard {
                    MotionCover(
                        modifier = Modifier.fillMaxWidth().height(SizePreviewHeight),
                        preset = transition,
                        source = motion.sourceKey.takeUnless { motion.origin == DemoRoutes.MotionOrigin.ListItem },
                    )
                    AppBasicComponent(
                        title = stringResource(R.string.motion_detail),
                        summary = stringResource(R.string.motion_hint),
                    )
                }
            }
        }
    }
}

/**
 * 展示同一类别的非容器转场。
 * @param title 分类名称
 * @param presets 分类下的动画
 */
@Composable
private fun PresetGroup(title: String, vararg presets: AppPageTransition) {
    AppPreferenceCategory(title = title)
    AppCard {
        AppListGroup {
            presets.forEach { preset ->
                item(key = preset.name) {
                    AppArrowPreference(
                        title = stringResource(preset.title()),
                        summary = if (preset == AppPageTransition.DepthPush) stringResource(R.string.motion_default) else null,
                        onClick = { DemoNavigator.toMotion(preset) },
                    )
                }
            }
        }
    }
}

/** 业务列表的标准写法，正文负责导航，行尾开关只控制示例摘要。 */
@Composable
private fun StandardNavigationRows() {
    var showSummary by rememberSaveable { mutableStateOf(true) }
    AppColumn {
        AppPreferenceCategory(title = stringResource(R.string.motion_standard))
        AppCard {
            AppListGroup {
                item(key = "list-guide") {
                    AppArrowPreference(
                        title = stringResource(R.string.guide_list),
                        summary = if (showSummary) stringResource(R.string.guide_list_summary) else null,
                        containerTransform = true,
                        onClick = DemoNavigator::toListGuide,
                    )
                }
                item(key = "composer") {
                    AppSwitchWithDividerPreference(
                        title = stringResource(R.string.composer_states_title),
                        summary = stringResource(R.string.motion_switch_example),
                        checked = showSummary,
                        onCheckedChange = { showSummary = it },
                        containerTransform = true,
                        onClick = DemoNavigator::toComposerStates,
                    )
                }
            }
        }
    }
}

/** 分组内的每个跳转行独立提供容器边界。 */
@Composable
private fun MotionListItems() {
    AppColumn {
        AppPreferenceCategory(title = stringResource(R.string.motion_list))
        AppCard {
            AppListGroup {
                AppPageTransition.entries.filter { it.demoSource != null }.forEach { preset ->
                    item(key = preset.name) {
                        val origin = DemoRoutes.MotionOrigin.ListItem
                        val source = requireNotNull(DemoRoutes.Motion(preset, origin).sourceKey)
                        val navigation = rememberListNavigation(source) { DemoNavigator.toMotion(preset, origin) }
                        AppArrowPreference(
                            modifier = navigation.modifier,
                            title = stringResource(preset.title()),
                            onClick = navigation.onClick,
                        )
                    }
                }
            }
        }
    }
}

/** 同屏对照共享轴和网格容器展开。 */
@Composable
private fun MotionGrid() {
    AppColumn {
        AppPreferenceCategory(title = stringResource(R.string.motion_grid))
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
            MotionGridRow(AppPageTransition.SharedAxisX, AppPageTransition.SharedAxisY)
            MotionGridRow(AppPageTransition.SharedAxisZ, AppPageTransition.ContainerTransform)
        }
    }
}

/**
 * 等宽排列两个转场入口。
 * @param first 起始侧预设
 * @param second 结束侧预设
 */
@Composable
private fun MotionGridRow(first: AppPageTransition, second: AppPageTransition) {
    AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium)) {
        listOf(first, second).forEach { preset ->
            val origin = DemoRoutes.MotionOrigin.Grid
            // 共享轴使用整页位移，仅容器变换登记网格卡片边界。
            val source = DemoRoutes.Motion(preset, origin).sourceKey
            val cell = Modifier.weight(1f)
            AppCard(
                modifier = if (source == null) cell else cell.appNavSource(source, RadiusExtraLarge, AppColors.surfaceContainer),
                insideMargin = PaddingValues(SpacePaddingLarge),
                onClick = { DemoNavigator.toMotion(preset, origin) },
            ) {
                AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
                    MotionCover(Modifier.fillMaxWidth().height(SizeChatImageThumbnailHeight), preset, source)
                    AppText(text = stringResource(preset.title()))
                }
            }
        }
    }
}

/**
 * 使用引导页插画配对入口和详情，纯列表行仅展开容器。
 * @param modifier 封面尺寸
 * @param preset 转场预设
 * @param source 封面来源标识
 */
@Composable
private fun MotionCover(modifier: Modifier, preset: AppPageTransition, source: String?) {
    val image = when (preset) {
        AppPageTransition.CardLift, AppPageTransition.SharedAxisX -> CoreRes.drawable.img_guide_ai
        AppPageTransition.Zoom, AppPageTransition.SharedAxisY -> CoreRes.drawable.img_guide_rule
        AppPageTransition.SharedAxisZ -> CoreRes.drawable.img_guide_record
        else -> CoreRes.drawable.img_guide_market
    }
    val cover = if (source == null) modifier else modifier.appNavSharedElement("$source.cover", ShapeMedium)
    Image(painter = painterResource(image), contentDescription = null, modifier = cover.clip(ShapeMedium))
}

/** 动画列表明暗预览。 */
@ScreenPreview
@ScreenPreviewDark
@Composable
private fun MotionListPreview() {
    AppTheme { MotionScreen(DemoRoutes.Motion()) }
}

/** 详情明暗预览。 */
@ScreenPreview
@ScreenPreviewDark
@Composable
private fun MotionDetailPreview() {
    AppTheme { MotionScreen(DemoRoutes.Motion(AppPageTransition.Zoom)) }
}
