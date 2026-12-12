package com.joker.defthand.feature.record.api.preview

import com.joker.defthand.feature.record.api.model.RecordAppearance
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordPlayback
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepType
import com.joker.defthand.feature.record.api.state.RecordMacroState

/**
 * 录制悬浮窗预览数据。
 *
 * 悬浮窗组件直接读取进程级宏状态，设计期无法初始化本地存储，因此以静态数据提供给预览，
 * 保证预览不访问运行时状态与存储。
 *
 * @author Joker.X
 */

/** 预览用分类。 */
val previewCategories: List<RecordCategory> = listOf(
    RecordCategory(id = "game", name = "游戏"),
    RecordCategory(id = "work", name = "办公"),
)

/** 预览用宏，覆盖启用、停用、分类与操作步骤等展示分支。 */
val previewMacros: List<RecordMacro> = listOf(
    RecordMacro(
        id = "1",
        name = "签到领取",
        categoryId = "work",
        enabled = true,
        steps = listOf(
            RecordStep(type = RecordStepType.CLICK, startX = 0.5f, startY = 0.32f),
            RecordStep(
                type = RecordStepType.SWIPE,
                startX = 0.5f,
                startY = 0.8f,
                endX = 0.5f,
                endY = 0.3f,
                durationMs = 320L,
                delayMs = 480L,
            ),
            RecordStep(type = RecordStepType.CLICK, startX = 0.82f, startY = 0.28f, delayMs = 1_200L),
        ),
        playback = RecordPlayback(showTrack = true, speed = 2, repeatCount = 3, delaySeconds = 1),
        appearance = RecordAppearance(size = 120, alpha = 90),
    ),
    RecordMacro(
        id = "2",
        name = "每日任务",
        categoryId = "game",
        enabled = true,
        steps = listOf(
            RecordStep(type = RecordStepType.LONG_PRESS, startX = 0.25f, startY = 0.6f, durationMs = 900L),
        ),
        playback = RecordPlayback(speed = 1, repeatCount = 1),
        appearance = RecordAppearance(size = 100, alpha = 100),
    ),
    RecordMacro(
        id = "3",
        name = "自动翻页",
        categoryId = RecordMacroState.ALL_CATEGORY_ID,
        enabled = false,
        steps = listOf(
            RecordStep(type = RecordStepType.INPUT, startX = 0.5f, startY = 0.2f, text = "deft"),
        ),
    ),
)
