package com.joker.defthand.feature.ai.impl.component

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge

/** 灵动岛形变动画时长（毫秒）。所有尺寸属性共用同一时长，保证同步、不抽搐。 */
const val AI_ISLAND_MORPH_MS = 340

/** 灵动岛展开/确认态卡片宽度。 */
val AiIslandCardWidth = 352.dp

/** 展开卡片基础高度（含头像、标题、任务、活动状态与操作区）。 */
private val AiIslandExpandedBaseHeight = 226.dp

/** 展开卡片每个步骤行的高度（含行间距）。 */
private val AiIslandStepHeight = 26.dp

/** 展开卡片最大高度；超出后由步骤区滚动。 */
private val AiIslandExpandedMaxHeight = 440.dp

/**
 * 展开卡片高度：随步骤数增长，超过上限后由步骤区滚动。
 *
 * @param stepCount 计划步骤数
 * @return 卡片高度
 * @author Joker.X
 */
fun aiIslandExpandedHeight(stepCount: Int): Dp =
    (AiIslandExpandedBaseHeight + AiIslandStepHeight * stepCount.coerceAtLeast(1))
        .coerceAtMost(AiIslandExpandedMaxHeight)

/** 灵动岛确认卡片高度。 */
val AiIslandConfirmHeight = 170.dp

/** 灵动岛卡片态圆角。 */
val AiIslandCardCorner = 30.dp

/** 灵动岛水平内边距（设计稿「中等边距」）。 */
val AiIslandHorizontalPadding = SpaceHorizontalMedium

/** 灵动岛卡片态垂直内边距。 */
val AiIslandVerticalPadding = SpacePaddingLarge
