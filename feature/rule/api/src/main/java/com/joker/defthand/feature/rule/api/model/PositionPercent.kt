package com.joker.defthand.feature.rule.api.model

/**
 * 坐标位置的百分比换算。
 *
 * gkd 的坐标是数学表达式，直接书写对多数用户太难；页面用「横向 / 纵向百分比」滑杆录入，
 * 并生成 `width * 0.xxxx` 形式的表达式。已经手写的表达式如果符合这一形式，也能反解回百分比，
 * 否则滑杆回落到默认值时不会覆盖用户已有的表达式，直到用户主动拖动滑杆。
 *
 * @author Joker.X
 */

/** 横向百分比表达式的匹配规则。 */
private val horizontalPattern = Regex("""^\s*width\s*\*\s*([0-9]*\.?[0-9]+)\s*$""")

/** 纵向百分比表达式的匹配规则。 */
private val verticalPattern = Regex("""^\s*height\s*\*\s*([0-9]*\.?[0-9]+)\s*$""")

/** 默认横向百分比，与常见关闭按钮位置接近。 */
const val DEFAULT_HORIZONTAL_PERCENT: Float = 0.9f

/** 默认纵向百分比，与常见关闭按钮位置接近。 */
const val DEFAULT_VERTICAL_PERCENT: Float = 0.1f

/**
 * 反解横向百分比。
 *
 * @return 百分比取值（0..1），表达式不符合百分比形式时返回 null
 * @author Joker.X
 */
fun PositionDraft.horizontalPercent(): Float? {
    val raw = listOfNotNull(left, x).firstOrNull() ?: return null
    return horizontalPattern.find(raw)?.groupValues?.get(1)?.toFloatOrNull()
}

/**
 * 反解纵向百分比。
 *
 * @return 百分比取值（0..1），表达式不符合百分比形式时返回 null
 * @author Joker.X
 */
fun PositionDraft.verticalPercent(): Float? {
    val raw = listOfNotNull(top, y).firstOrNull() ?: return null
    return verticalPattern.find(raw)?.groupValues?.get(1)?.toFloatOrNull()
}

/**
 * 写入百分比并生成对应表达式。
 *
 * 只覆盖横向的 `left` 与纵向的 `top`，其余绝对坐标与右 / 下偏移保持原值，
 * 避免用户已经手写的其它表达式被清空。
 *
 * @param horizontal 横向百分比（0..1）
 * @param vertical 纵向百分比（0..1）
 * @return 写回后的位置草稿
 * @author Joker.X
 */
fun PositionDraft.withPercent(horizontal: Float, vertical: Float): PositionDraft = copy(
    left = "width * ${formatPercent(horizontal)}",
    top = "height * ${formatPercent(vertical)}",
)

/**
 * 写入百分比并生成绝对坐标表达式。
 *
 * 滑动参数用绝对坐标描述起止点，因此这里改写 `x` 与 `y`，与点击坐标使用的 `left` / `top` 区分开。
 *
 * @param horizontal 横向百分比（0..1）
 * @param vertical 纵向百分比（0..1）
 * @return 写回后的位置草稿
 * @author Joker.X
 */
fun PositionDraft.withAbsolutePercent(horizontal: Float, vertical: Float): PositionDraft = copy(
    x = "width * ${formatPercent(horizontal)}",
    y = "height * ${formatPercent(vertical)}",
)

/**
 * 把百分比格式化为表达式字面量。
 *
 * 固定四位小数与 gkd 订阅中的书写习惯一致，同时避免浮点误差产生超长尾数。
 *
 * @param value 百分比（0..1）
 * @return 表达式字面量
 * @author Joker.X
 */
fun formatPercent(value: Float): String {
    val clamped = value.coerceIn(0f, 1f)
    return String.format(java.util.Locale.US, "%.4f", clamped)
}
