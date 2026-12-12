package com.joker.defthand.feature.ai.impl.runtime.voice
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 识别结果保守清理。
 *
 * 智能纠错开关开启时，在回填输入框前做不改变语义的整理：去掉句首句尾空白、压缩连续空白、
 * 清理常见口癖词与重复标点。不做改写或补全，避免把用户的表达替换成模型猜测的内容。
 *
 * @author Joker.X
 */
internal object AiSpeechTranscriptRefiner {

    /**
     * 清理识别文本。
     *
     * @param text 原始识别文本
     * @return 清理后的文本
     * @author Joker.X
     */
    fun refine(text: String): String {
        var result = text.trim()
        if (result.isEmpty()) return result
        FILLERS.forEach { filler -> result = result.replace(filler, "") }
        result = MULTI_SPACE.replace(result, " ")
        result = MULTI_PUNCTUATION.replace(result, "\$1")
        return result.trim()
    }

    /** 句首口癖词。 */
    private val FILLERS = listOf("嗯，", "嗯 ", "呃，", "呃 ", "那个，", "那个 ")

    /** 连续空白。 */
    private val MULTI_SPACE = Regex("[ \t]{2,}")

    /** 重复标点。 */
    private val MULTI_PUNCTUATION = Regex("([，。！？；：,.!?;:])\\1+")
}
