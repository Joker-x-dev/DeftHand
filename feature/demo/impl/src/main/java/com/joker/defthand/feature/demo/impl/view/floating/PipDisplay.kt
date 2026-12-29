package com.joker.defthand.feature.demo.impl.view.floating

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.R
import kotlin.math.roundToInt

/** 虚拟屏以固定视口排版，随窗口整体缩放，避免拖动四角时文字反复换行。 */
@Composable
fun PipDisplay() {
    Column(
        modifier = Modifier.fillMaxSize().layout { measurable, bounds ->
            val width = 360.dp.roundToPx()
            val height = (width / 0.46f).roundToInt()
            val screen = measurable.measure(Constraints.fixed(width, height))
            val scale = maxOf(bounds.maxWidth.toFloat() / width, bounds.maxHeight.toFloat() / height)
            layout(bounds.maxWidth, bounds.maxHeight) {
                screen.placeWithLayer(0, 0) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                }
            }
        }.background(AppColors.surface).padding(horizontal = SpacePaddingLarge).padding(top = 88.dp),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        AppText(stringResource(R.string.floating_title), level = AppTextLevel.TITLE)
        // 固定视口展示前三组，避免末组被裁成半行。
        windowGroups().take(3).forEach { (label, scenes) ->
            AppPreferenceCategory(label)
            AppCard {
                AppListGroup {
                    scenes.forEach { scene ->
                        item(key = scene) {
                            AppBasicComponent(title = scene.title(), startAction = { AppPreferenceIcon(scene.icon()) })
                        }
                    }
                }
            }
        }
    }
}
