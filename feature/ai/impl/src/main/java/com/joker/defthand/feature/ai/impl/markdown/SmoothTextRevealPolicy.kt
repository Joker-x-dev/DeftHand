package com.joker.defthand.feature.ai.impl.markdown

import java.text.BreakIterator
import java.util.Locale
import kotlin.math.max

/**
 * 计算文本的字素边界。
 *
 * @param text 文本
 * @return 字素边界数组，首项为 0，末项为文本长度
 * @author Joker.X
 */
internal fun graphemeBoundaries(text: String): IntArray {
    if (text.isEmpty()) return intArrayOf(0)

    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(text)
    val result = ArrayList<Int>(text.length + 1)
    var boundary = iterator.first()
    while (boundary != BreakIterator.DONE) {
        result += boundary
        boundary = iterator.next()
    }
    if (result.lastOrNull() != text.length) result += text.length
    return result.toIntArray()
}

/**
 * 为只追加文本增量维护字素边界。
 *
 * 新内容可能把旧文本的最后一个字素继续延长，例如组合音标、组合 emoji、旗帜和换行符组合。
 * 因此保留倒数第二个边界之前的结果，只重算最后一个旧字素和新增后缀，避免每个流式分片都
 * 从头扫描整条回答。
 *
 * @param previousText 上一次文本
 * @param previousBoundaries 上一次字素边界
 * @param text 新文本
 * @return 新文本的字素边界
 * @author Joker.X
 */
internal fun updateGraphemeBoundaries(
    previousText: String,
    previousBoundaries: IntArray,
    text: String,
): IntArray {
    if (
        previousText.isEmpty() ||
        !text.startsWith(previousText) ||
        previousBoundaries.isEmpty() ||
        previousBoundaries.first() != 0 ||
        previousBoundaries.last() != previousText.length
    ) {
        return graphemeBoundaries(text)
    }
    if (text == previousText) return previousBoundaries

    val restartBoundaryIndex = (previousBoundaries.lastIndex - 1).coerceAtLeast(0)
    val restartOffset = previousBoundaries[restartBoundaryIndex]
    val suffixBoundaries = graphemeBoundaries(text.substring(restartOffset))
    return IntArray(restartBoundaryIndex + suffixBoundaries.size).also { merged ->
        for (index in 0 until restartBoundaryIndex) {
            merged[index] = previousBoundaries[index]
        }
        suffixBoundaries.forEachIndexed { index, boundary ->
            merged[restartBoundaryIndex + index] = restartOffset + boundary
        }
    }
}

/**
 * 计算当前应达到的显现速度。
 *
 * @param totalBacklog 当前积压的字素数
 * @return 每秒显现的字素数
 * @author Joker.X
 */
internal fun smoothRevealSpeed(totalBacklog: Float): Float =
    max(BASE_REVEAL_GRAPHEMES_PER_SECOND, totalBacklog / TARGET_CATCH_UP_SECONDS)

/**
 * 计算单帧的显现推进量。
 *
 * @param current 当前进度
 * @param target 目标进度
 * @param elapsedSeconds 帧间隔秒数
 * @param totalBacklog 当前积压的字素数
 * @return 推进后的进度
 * @author Joker.X
 */
internal fun advanceSmoothReveal(
    current: Float,
    target: Float,
    elapsedSeconds: Float,
    totalBacklog: Float,
): Float {
    if (current >= target) return target
    // 帧间隔已在调用侧限制在上限内，单帧推进量由自适应速度决定；不能加每帧一字素的硬上限，
    // 否则积压时追赶速度失效，输出会稳定滞后于模型。
    val advance = (smoothRevealSpeed(totalBacklog) * elapsedSeconds).coerceAtLeast(0f)
    return (current + advance).coerceAtMost(target)
}

/** 基础显现速度，单位字素每秒。 */
private const val BASE_REVEAL_GRAPHEMES_PER_SECOND = 36f

/** 追平积压内容的目标耗时，单位秒。 */
private const val TARGET_CATCH_UP_SECONDS = 0.20f
