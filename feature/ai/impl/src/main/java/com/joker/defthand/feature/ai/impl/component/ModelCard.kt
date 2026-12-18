package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.component.loading.AppLinearProgressIndicator
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Scaffold
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes

/** 卡片操作按钮的最小高度，保持紧凑不占满整行。 */
private val CardActionMinHeight = 36.dp

/**
 * 模型卡片上的一个操作。
 *
 * @param icon 图标
 * @param label 文案
 * @param onClick 点击回调
 * @author Joker.X
 */
data class ModelCardAction(
    val icon: Painter,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * 模型卡片，展示标题、状态行、展开说明与底部操作。
 *
 * 标题与状态行在左，右上角为展开 / 收起；展开后渐显说明；底部固定「删除」与「主操作」两颗按钮，
 * 收起时为图标胶囊并靠右排列，展开时为整宽图标+文字胶囊，用共享元素平滑形变。
 *
 * @param title 标题
 * @param statusText 状态行文本（体积 / 地址等）
 * @param description 展开后的说明；为空时不展示
 * @param modifier 修饰符
 * @param progress 下载进度（0..1），非空时展示进度条
 * @param leadingAction 底部次要操作，如删除；为空时不展示，使用次要容器色
 * @param primaryAction 底部主操作，如性能调节 / 下载；为空时不展示，使用主题主色
 * @param primaryEnabled 主操作是否可用
 * @param initiallyExpanded 是否默认展开
 * @author Joker.X
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ModelCard(
    title: String,
    statusText: String,
    description: String,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    leadingAction: ModelCardAction? = null,
    primaryAction: ModelCardAction? = null,
    primaryEnabled: Boolean = true,
    initiallyExpanded: Boolean = false,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    AppBox(
        modifier = modifier
            .clip(ShapeMedium)
            .background(AppColors.surfaceContainer)
            .clickable { expanded = !expanded },
    ) {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            padding = SpacePaddingMedium,
        ) {
            // 标题 + 状态行 + 折叠图标。
            AppColumn(
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            ) {
                AppRow(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    AppColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                    ) {
                        AppText(
                            text = title,
                            level = AppTextLevel.BODY,
                            color = AppColors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = SpaceHorizontalSmall),
                        )
                        AppText(
                            text = statusText,
                            level = AppTextLevel.SECONDARY,
                            color = AppColors.onSurfaceContainerVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // 右上角：展开 / 收起，切换时淡入淡出，避免图标突变。
                    AnimatedContent(
                        targetState = expanded,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "model_expand_icon",
                    ) { isExpanded ->
                        CommonIcon(
                            painter = if (isExpanded) {
                                painterResource(AiRes.drawable.ic_tabler_arrows_minimize)
                            } else {
                                painterResource(AiRes.drawable.ic_tabler_arrows_maximize)
                            },
                            contentDescription = null,
                            tint = AppColors.onSurfaceContainerVariant,
                        )
                    }
                }
                // 展开说明。
                AnimatedContent(targetState = expanded, label = "model_description") { isExpanded ->
                    if (isExpanded && description.isNotBlank()) {
                        AppText(
                            text = description,
                            level = AppTextLevel.SECONDARY,
                            color = AppColors.onSurfaceContainerVariant,
                        )
                    }
                }
            }
            // 下载中的线性进度条。
            if (progress != null) {
                AppLinearProgressIndicator(
                    progress = progress,
                    modifier = Modifier.fillMaxWidth(),
                    height = SpaceVerticalXSmall,
                )
            }
            // 底部操作：按钮靠右并排；位于可点区域之外。
            if (leadingAction != null || primaryAction != null) {
                SharedTransitionLayout {
                    AnimatedContent(targetState = expanded, label = "model_actions") { isExpanded ->
                        // 捕获动画可见性作用域，供下方按钮共享元素使用。
                        val actionVisibilityScope = this
                        AppRow(
                            horizontalArrangement = Arrangement.spacedBy(
                                SpaceHorizontalSmall,
                                Alignment.End,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leadingAction?.let { action ->
                                CardActionButton(
                                    action = action,
                                    expanded = isExpanded,
                                    primary = false,
                                    enabled = true,
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    animatedVisibilityScope = actionVisibilityScope,
                                )
                            }
                            primaryAction?.let { action ->
                                CardActionButton(
                                    action = action,
                                    expanded = isExpanded,
                                    primary = true,
                                    enabled = primaryEnabled,
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    animatedVisibilityScope = actionVisibilityScope,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 卡片底部操作胶囊按钮。
 *
 * 收起时只显示图标、靠右排列；展开时显示图标与文字并均分宽度，用共享元素平滑过渡。
 * 主操作使用主题主色，次要操作使用次要容器色。
 *
 * @param action 操作
 * @param expanded 是否处于展开态
 * @param primary 是否为主操作（使用主题主色，否则使用次要容器色）
 * @param enabled 是否可用
 * @param sharedTransitionScope 共享元素作用域
 * @param animatedVisibilityScope 动画可见性作用域
 * @author Joker.X
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun RowScope.CardActionButton(
    action: ModelCardAction,
    expanded: Boolean,
    primary: Boolean,
    enabled: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
) {
    with(sharedTransitionScope) {
        // 收起时保持内容宽度靠右；展开时均分整行宽度。
        var buttonModifier: Modifier = Modifier.sharedElement(
            sharedContentState = rememberSharedContentState(key = "model_action_${action.label}"),
            animatedVisibilityScope = animatedVisibilityScope,
        )
        if (expanded) {
            buttonModifier = buttonModifier.weight(1f)
        }
        // 按钮使用 insideMargin 参数，AppButton 未暴露该能力，保留 COUI Button。
        Button(
            onClick = action.onClick,
            enabled = enabled,
            modifier = buttonModifier,
            // 圆角胶囊：取轮角令牌，小按钮上等效为药丸形。
            cornerRadius = RadiusExtraLarge,
            // 宽度跟随内容：COUI 默认 132dp 最小宽会让图标按钮变成大胶囊。
            minWidth = 0.dp,
            minHeight = CardActionMinHeight,
            // COUI 次要按钮配色：secondaryButton 容器 + labelPrimary 内容（深色图标与文字）。
            colors = if (primary) {
                ButtonDefaults.buttonColorsPrimary()
            } else {
                ButtonDefaults.buttonColors()
            },
            insideMargin = PaddingValues(
                horizontal = SpacePaddingMedium,
                vertical = SpaceVerticalXSmall,
            ),
        ) {
            AppRow(
                fillMaxWidth = false,
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
            ) {
                CommonIcon(painter = action.icon, contentDescription = null)
                if (expanded) {
                    AppText(text = action.label, level = AppTextLevel.SECONDARY)
                }
            }
        }
    }
}

/**
 * 可下载模型卡片预览（底部下载按钮）。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ModelCardDownloadablePreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            ModelCard(
                title = "Gemma 4 E4B",
                statusText = "3.7 GB · 支持图片",
                description = "能力更强，需要更大内存。",
                primaryAction = ModelCardAction(painterResource(CoreRes.drawable.ic_tabler_download), "下载", {}),
            )
        }
    }
}

/**
 * 下载中模型卡片预览（线性进度条）。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ModelCardDownloadingPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            ModelCard(
                title = "Gemma 4 E4B",
                statusText = "正在下载 42%",
                description = "",
                progress = 0.42f,
                primaryAction = ModelCardAction(painterResource(CoreRes.drawable.ic_tabler_download), "下载", {}),
            )
        }
    }
}

/**
 * 已安装模型卡片预览（展开态，底部删除 + 性能调节）。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ModelCardInstalledPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            ModelCard(
                title = "Gemma 4 E2B",
                statusText = "2.4 GB · 支持图片",
                description = "支持图文输入，32K 上下文，综合能力好。",
                leadingAction = ModelCardAction(painterResource(CoreRes.drawable.ic_tabler_trash), "删除", {}),
                primaryAction = ModelCardAction(painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal), "性能调节", {}),
                initiallyExpanded = true,
            )
        }
    }
}

/**
 * 导入模型卡片预览（无说明文本，底部删除 + 性能调节）。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ModelCardImportedPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            ModelCard(
                title = "gemma-4-E2B-it.litertlm",
                statusText = "2.6 GB",
                description = "",
                leadingAction = ModelCardAction(painterResource(CoreRes.drawable.ic_tabler_trash), "删除", {}),
                primaryAction = ModelCardAction(painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal), "性能调节", {}),
            )
        }
    }
}
