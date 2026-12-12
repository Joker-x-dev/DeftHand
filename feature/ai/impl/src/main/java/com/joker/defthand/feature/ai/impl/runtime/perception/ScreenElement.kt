package com.joker.defthand.feature.ai.impl.runtime.perception

import android.graphics.Rect
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 元素采集来源。
 *
 * @author Joker.X
 */
enum class ElementSource {
    /** 无障碍节点树。 */
    NODE,

    /** 光学字符识别。 */
    OCR,
}

/**
 * 控件状态标记。
 *
 * 取值限定为勾选、选中、展开、按下与不可用五种；与 Mika 的 UiStates 常量保持一致，
 * 便于两侧的元素表文本互通。
 *
 * @author Joker.X
 */
object ElementStates {
    /** 已勾选。 */
    const val CHECKED = "checked"

    /** 已选中。 */
    const val SELECTED = "selected"

    /** 已展开。 */
    const val EXPANDED = "expanded"

    /**
     * 按下中。
     *
     * 无障碍节点不暴露按下的实时状态，手机侧采集不会产出该值；
     * 常量保留用于与 Mika 的状态名对齐，并承接网页类元素来源。
     */
    const val PRESSED = "pressed"

    /** 不可用，控件虽在屏上但无法交互。 */
    const val DISABLED = "disabled"

    /** 全部合法状态名。 */
    val ALL: Set<String> = setOf(CHECKED, SELECTED, EXPANDED, PRESSED, DISABLED)
}

/**
 * 屏幕元素。
 *
 * 模型只按 [index] 指代目标，定位由端侧依据 [bounds] 完成，模型不输出坐标。
 * [focused]、[states]、[secret] 三个字段的语义参考 Mika 的 UiElement
 * （com.wangzan101.mika.core.uistate.UiElement），移植时按本项目元素模型裁剪，
 * 移除了 Mika 的网页专用字段，仅保留手机无障碍可判定的部分。
 *
 * @param index 当轮编号，仅当轮有效
 * @param text 显示文本
 * @param desc 内容描述，仅节点树提供
 * @param bounds 屏幕坐标范围
 * @param source 采集来源
 * @param clickable 是否可点击，节点可判定，OCR 靠推断
 * @param editable 是否为可输入控件，用于提示模型输入文字的目标
 * @param resourceId 资源标识，仅节点树提供，已去除包名前缀
 * @param className 控件类名，仅节点树提供，已取末段
 * @param hint 输入框提示文本，仅节点树提供
 * @param error 输入框错误文本，仅节点树提供
 * @param focused 是否持有输入焦点，输入动作会落在该控件上
 * @param states 控件此刻成立的状态集合，取值见 [ElementStates]
 * @param secret 是否为密码框，内容不得进入元素表
 * @author Joker.X
 */
data class ScreenElement(
    val index: Int,
    val text: String?,
    val desc: String?,
    val bounds: Rect,
    val source: ElementSource,
    val clickable: Boolean,
    val editable: Boolean = false,
    val resourceId: String? = null,
    val className: String? = null,
    val hint: String? = null,
    val error: String? = null,
    val focused: Boolean = false,
    val states: Set<String> = emptySet(),
    val secret: Boolean = false,
) {
    /** 元素中心点横坐标。 */
    val centerX: Float get() = bounds.exactCenterX()

    /** 元素中心点纵坐标。 */
    val centerY: Float get() = bounds.exactCenterY()

    /**
     * 用于展示与匹配的名称。
     *
     * @return 优先文本，其次内容描述
     * @author Joker.X
     */
    val label: String get() = text?.takeIf { it.isNotBlank() } ?: desc.orEmpty()
}

/**
 * 判断元素内容是否需要向模型遮蔽。
 *
 * 密码框即便带有文本或内容描述也不得进入元素表，避免明文口令经提示词外泄；
 * 判断与格式化分离，便于调用方在生成提示词前独立复核。
 *
 * @param element 屏幕元素
 * @return 需要遮蔽内容时为 true
 * @author Joker.X
 */
fun isSensitiveHidden(element: ScreenElement): Boolean = element.secret
