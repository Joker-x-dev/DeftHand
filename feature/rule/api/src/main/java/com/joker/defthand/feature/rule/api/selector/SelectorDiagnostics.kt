package com.joker.defthand.feature.rule.api.selector

/**
 * 选择器诊断结果。
 *
 * 编辑器需要把语法与类型错误定位到具体字符区间，因此这里保留引擎抛出的原始错误信息、
 * 出错范围与期望 / 实际取值，不做文案改写，保证页面提示与规则加载时的报错完全一致。
 *
 * @param message 引擎给出的可读错误信息，已包含出错位置
 * @param range 出错字符区间，为空表示无法定位
 * @param isTypeError 是否为类型错误，false 表示语法错误
 * @param expected 期望的取值描述
 * @param actual 实际读到的取值描述
 * @author Joker.X
 */
data class SelectorDiagnostic(
    val message: String,
    val range: SourceRange? = null,
    val isTypeError: Boolean = false,
    val expected: String? = null,
    val actual: String? = null,
)

/**
 * 选择器诊断与格式化入口。
 *
 * 规则编辑器在用户输入选择器时实时调用本对象：语法错误与类型错误都按「首个错误」返回，
 * 与 `RawSubscription` 在订阅加载阶段的校验口径一致，避免编辑器放行、加载时又判非法的割裂。
 *
 * @author Joker.X
 */
object SelectorDiagnostics {

    /** 诊断缓存容量，限制输入过程中不同文本占用的内存。 */
    private const val DIAGNOSTIC_CACHE_CAPACITY = 256

    /** 诊断结果缓存，按最近最少使用淘汰，避免每次校验重复解析与类型检查。 */
    private val diagnosticCache = object : LinkedHashMap<String, CachedDiagnostic>(
        DIAGNOSTIC_CACHE_CAPACITY,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedDiagnostic>?): Boolean =
            size > DIAGNOSTIC_CACHE_CAPACITY
    }

    /** 单条选择器文本的诊断缓存值，允许合法文本缓存空结果。 */
    private data class CachedDiagnostic(val diagnostic: SelectorDiagnostic?)

    /**
     * 校验选择器文本。
     *
     * @param source 选择器文本
     * @return 首个诊断结果，文本合法或为空时返回 null
     * @author Joker.X
     */
    fun diagnose(source: String): SelectorDiagnostic? {
        if (source.isBlank()) return null
        synchronized(diagnosticCache) {
            diagnosticCache[source]?.let { cached -> return cached.diagnostic }
        }
        val diagnostic = diagnoseUncached(source)
        synchronized(diagnosticCache) {
            diagnosticCache[source] = CachedDiagnostic(diagnostic)
        }
        return diagnostic
    }

    /**
     * 解析并校验选择器文本，不读取缓存。
     *
     * @param source 选择器文本
     * @return 首个诊断结果，文本合法时返回 null
     * @author Joker.X
     */
    private fun diagnoseUncached(source: String): SelectorDiagnostic? {
        val selector = when (val result = Selector.parse(source)) {
            is SelectorParseResult.Success -> result.value
            is SelectorParseResult.Failure -> {
                val error = result.error
                return SelectorDiagnostic(
                    message = error.message,
                    range = error.range,
                    isTypeError = false,
                    expected = error.expected,
                    actual = error.actual,
                )
            }
        }
        return when (val result = selector.validateType(ruleSelectorTypeModel)) {
            is SelectorTypeResult.Success -> null
            is SelectorTypeResult.Failure -> {
                val error = result.error
                SelectorDiagnostic(
                    message = error.message,
                    range = error.range,
                    isTypeError = true,
                    expected = error.expected,
                    actual = error.actual,
                )
            }
        }
    }

    /**
     * 规范化选择器文本。
     *
     * 借助引擎的打印器统一空格、括号与关系偏移写法，用于页面上的「格式化」操作；
     * 文本非法时返回 null，交由调用方保留用户原始输入。
     *
     * @param source 选择器文本
     * @return 规范化后的文本，文本非法时返回 null
     * @author Joker.X
     */
    fun format(source: String): String? {
        return when (val result = Selector.parse(source)) {
            is SelectorParseResult.Success -> result.value.toString()
            is SelectorParseResult.Failure -> null
        }
    }

    /**
     * 分词，供编辑器做语法高亮。
     *
     * 分词器对非法内容保持容错，因此可以在用户输入过程中持续调用。
     *
     * @param source 选择器文本
     * @return 词元数组，可直接驱动 AnnotatedString 高亮
     * @author Joker.X
     */
    fun tokenize(source: String): Array<out SelectorToken> = Selector.tokenize(source)
}
