// Copyright 2026, mochi-compose contributors
// SPDX-License-Identifier: Apache-2.0

// 适配妙手的页面生命周期、系统触感和 Compose 模糊接口。
package com.joker.defthand.feature.launch.impl.view

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SizeGuideBlur
import com.joker.defthand.feature.launch.impl.R
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
/**
 * 手写的词：按书写顺序的中心线笔画，[box] 为设计稿范围。
 * @param paths 矢量中心线
 * @param box 设计范围
 * @param lift 是否逐笔提笔，连笔时按字母分段
 */
private class InkWord(paths: List<String>, val box: Rect, val lift: Boolean) {
    /** 笔画路径。 */
    val strokes: List<Path> = paths.map { PathParser().parsePathString(it).toPath() }
    /** 笔画长度。 */
    val lengths: FloatArray = strokes.map { PathMeasure().apply { setPath(it, false) }.length }.toFloatArray()
    /** 各笔书写时长。 */
    val durations: FloatArray = FloatArray(strokes.size) { i ->
        if (lift) 90f + lengths[i] * 1.35f else 120f + lengths[i] * 1.55f
    }
    /** 提笔间隔。 */
    val gap: Float = if (lift) 40f else 0f
    /** 各笔起始时间。 */
    val starts: FloatArray = FloatArray(strokes.size).also { s ->
        var acc = 0f
        for (i in strokes.indices) {
            s[i] = acc
            acc += durations[i] + gap
        }
    }
    /** 最后一笔结束时间。 */
    val end: Float = starts.last() + durations.last()
    /** 笔画速度曲线。 */
    val easing: Easing = if (lift) StrokeEasing else LetterEasing

    /**
     * 计算当前可见的笔画长度。
     * @param i 笔画序号
     * @param clock 书写时间，单位为毫秒
     * @return 已绘制长度
     */
    fun written(i: Int, clock: Float): Float {
        val t = ((clock - starts[i]) / durations[i]).coerceIn(0f, 1f)
        return lengths[i] * easing.transform(t)
    }
}

private val StrokeEasing = CubicBezierEasing(0.3f, 0.15f, 0.35f, 1f)

// 连笔字母交接处速度不归零
private val LetterEasing = CubicBezierEasing(0.32f, 0.12f, 0.5f, 0.9f)

private const val INK_WIDTH = 7f

private val Nihao = InkWord(
    listOf(
        // 第一字
        "M30,8 C26,22 18,34 8,44",
        "M21,30 L21,94",
        "M52,8 C49,18 44,26 38,32",
        "M44,22 L86,22 C84,30 80,36 76,40",
        "M64,34 L64,88 C64,94 60,95 54,90",
        "M48,52 C45,62 40,70 34,76",
        "M78,52 C84,60 88,68 90,74",
        // 第二字
        "M130,8 C126,30 120,48 116,58 C128,66 140,78 148,90",
        "M142,30 C140,56 130,78 114,92",
        "M110,46 L152,42",
        "M160,18 L192,16 C186,26 180,32 174,38",
        "M176,38 L176,88 C176,94 172,96 166,92",
        "M156,58 L200,54",
    ),
    Rect(0f, 0f, 208f, 102f),
    lift = true,
)

private val Hello = InkWord(
    listOf(
        // h
        "M14,104 C34,92 56,62 58,38 C60,18 50,12 44,16 C36,22 34,60 33,104 C38,84 48,72 58,72 C68,72 70,82 70,92 C70,100 72,104 80,103",
        // e
        "M80,103 C92,101 106,92 108,82 C110,72 100,68 94,72 C86,78 86,98 100,103 C112,107 124,98 132,86",
        // l
        "M132,86 C142,70 152,48 152,32 C152,18 144,14 140,18 C134,26 132,64 134,90 C135,100 140,104 148,102",
        // l
        "M148,102 C160,98 170,72 174,50 C177,32 172,16 166,18 C160,22 158,62 160,88 C161,100 168,104 176,100",
        // o
        "M176,100 C184,96 186,84 196,76 C206,70 218,74 218,88 C218,100 206,106 198,102 C190,98 190,82 202,76 C212,72 222,76 232,70",
    ),
    Rect(6f, 6f, 240f, 112f),
    lift = false,
)

private val Words = listOf(Nihao, Hello)

/** 写完一笔后的粗细回弹（t：写完后的 ms） */
private fun strokeBounce(t: Float, amount: Float): Float = if (t < 0f) 0f else amount * exp(-t / 150f) * sin(t / 46f)

/** 整个词写完后的缩放回弹 */
private fun wordBounce(t: Float): Float = if (t < 0f) 0f else 0.045f * exp(-t / 210f) * sin(t / 62f)

/**
 * 按笔顺交替书写中英文问候，页面不可见时不播放触感。
 * @param modifier 问候画布范围
 * @param active 欢迎页是否处于前台
 * @param startDelay 首次进入时等待宿主转场的时长
 */
@Composable
internal fun GuideGreeting(modifier: Modifier, active: Boolean, startDelay: Long) {
    val color = AppColors.primary
    val greeting = stringResource(R.string.guide_hello)
    val haptics = LocalHapticFeedback.current
    val owner = LocalLifecycleOwner.current
    val preview = LocalInspectionMode.current
    var index by remember { mutableIntStateOf(0) }
    val clock = remember { Animatable(if (preview) Nihao.end else 0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(active, owner, startDelay) {
        if (!active || preview) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // 系统关闭动效时固定问候，防止循环瞬间触发多次触感。
            if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) {
                clock.snapTo(Words[index].end)
                fade.snapTo(1f)
                return@repeatOnLifecycle
            }
            delay(650 + startDelay)
            while (true) {
                for (i in Words.indices) {
                    val word = Words[i]
                    index = i
                    fade.snapTo(1f)
                    clock.snapTo(0f)
                    for (s in word.strokes.indices) {
                        val end = word.starts[s] + word.durations[s]
                        clock.animateTo(end, tween(word.durations[s].toInt(), easing = LinearEasing))
                        if (word.lift || s == word.strokes.lastIndex) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        }
                        if (word.lift && s < word.strokes.lastIndex) {
                            clock.animateTo(end + word.gap, tween(word.gap.toInt(), easing = LinearEasing))
                        }
                    }
                    clock.animateTo(word.end + 1500f, tween(1500, easing = LinearEasing))
                    fade.animateTo(0f, tween(460, easing = FastOutSlowInEasing))
                    delay(180)
                }
            }
        }
    }
    val word = Words[index]
    val measure = remember { PathMeasure() }
    val part = remember { Path() }
    Canvas(
        modifier
            .graphicsLayer {
                alpha = fade.value
                val radius = SizeGuideBlur.toPx() * (1f - fade.value)
                renderEffect = if (radius > 0.5f) BlurEffect(radius, radius) else null
                val b = 1f + wordBounce(clock.value - word.end)
                scaleX = b
                scaleY = b
            }
            .semantics { contentDescription = greeting },
    ) {
        val c = clock.value
        val k = minOf(size.width / word.box.width, size.height / word.box.height)
        val dx = (size.width - word.box.width * k) / 2f - word.box.left * k
        val dy = (size.height - word.box.height * k) / 2f - word.box.top * k
        translate(dx, dy) {
            withTransform({ scale(k, k, Offset.Zero) }) {
                for (i in word.strokes.indices) {
                    val len = word.written(i, c)
                    if (len <= 0f) break
                    measure.setPath(word.strokes[i], false)
                    part.reset()
                    measure.getSegment(0f, len, part, true)
                    val doneAt = word.starts[i] + word.durations[i]
                    val width = INK_WIDTH * (1f + strokeBounce(c - doneAt, if (word.lift) 0.1f else 0.3f))
                    drawPath(part, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}
