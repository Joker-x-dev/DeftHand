package com.joker.defthand.feature.demo.impl.model

import com.joker.defthand.core.base.form.FormRules
import com.joker.defthand.feature.demo.api.R.string as Label

/** 控件的布局类型。 */
internal enum class FieldKind { INPUT, CHOICE, SHEET }

/**
 * 表单组件目录。组合表单仅在弹层内编辑。
 * @param kind 控件布局
 * @param title 控件标题
 */
internal enum class FormExample(val kind: FieldKind, val title: Int) {
    SINGLE(FieldKind.INPUT, Label.form_single),
    PASSWORD(FieldKind.INPUT, Label.form_password),
    MULTILINE(FieldKind.INPUT, Label.form_multiline),
    RANGE(FieldKind.INPUT, Label.form_range),
    REPEAT(FieldKind.INPUT, Label.form_repeat),
    DROPDOWN(FieldKind.CHOICE, Label.form_dynamic),
    SWITCH(FieldKind.CHOICE, Label.form_switches),
    INLINE(FieldKind.CHOICE, Label.form_horizontal),
    RADIO(FieldKind.CHOICE, Label.form_radio_group),
    CHECKBOX(FieldKind.CHOICE, Label.form_checkbox_group),
    PICKERS(FieldKind.CHOICE, Label.form_pickers),
    SEGMENT(FieldKind.CHOICE, Label.form_segment),
    SINGLE_CHIP(FieldKind.CHOICE, Label.form_chip_single),
    MULTI_CHIP(FieldKind.CHOICE, Label.form_chip_multi),
    STEPPER(FieldKind.CHOICE, Label.form_stepper),
    SLIDER(FieldKind.CHOICE, Label.form_slider),
    STEPPED(FieldKind.CHOICE, Label.form_discrete),
    MIXED(FieldKind.SHEET, Label.form_sheet_mix);

    /** 整页渲染和首错定位共用的字段顺序。 */
    companion object {
        /** 弹层自行校验，未打开时不阻止整页保存。 */
        val pageFields = entries.filterNot { it.kind == FieldKind.SHEET }
    }
}

/**
 * 单个控件示例的内存草稿。
 * @param text 主输入内容
 * @param phone 组合表单中的选填手机号
 * @param flag 主开关或下拉菜单是否选择自定义
 * @param dependent 从属开关
 * @param index 单选项或离散值
 * @param checked 复选项下标
 * @param number 连续滑块值
 * @param lower 区间下限原文
 * @param upper 区间上限原文
 * @param rows 动态输入行，键为稳定标识
 * @param count 弹层步进器的独立值
 * @param note 弹层备注
 * @param cycleIndex 原位切换选项的下标
 */
internal data class FieldSamples(
    val text: String = "",
    val phone: String = "",
    val flag: Boolean = false,
    val dependent: Boolean = true,
    val index: Int = 0,
    val checked: Set<Int> = setOf(0),
    val number: Float = 0.4f,
    val lower: String = "",
    val upper: String = "",
    val rows: Map<Int, String> = mapOf(1 to ""),
    val count: Int = 1,
    val note: String = "",
    val cycleIndex: Int = 0,
) {
    /** 区间任一端有值时，两端均需填写。 */
    val rangeRequired: Boolean get() = lower.isNotBlank() || upper.isNotBlank()

    /**
     * 只校验当前控件的可见输入，选填项留空时跳过格式检查。
     * @param type 控件类型
     * @return 字段键与错误资源，成对字段依次为 0 与 1，动态行使用稳定标识
     */
    fun errors(type: FormExample): Map<Int, Int> = buildMap {
        when (type) {
            FormExample.RANGE -> if (rangeRequired) {
                val min = FormRules.integerInRange(lower, 0..Int.MAX_VALUE)
                val max = FormRules.integerInRange(upper, 0..Int.MAX_VALUE)
                if (min == null) put(0, Label.form_invalid_number)
                if (max == null) put(1, Label.form_invalid_number)
                if (min != null && max != null && min > max) put(1, Label.form_invalid_range)
            }
            FormExample.REPEAT -> FormRules.duplicateKeys(rows).forEach { put(it, Label.form_duplicate) }
            FormExample.MIXED -> {
                if (!FormRules.validText(text)) put(0, Label.form_error_required)
                if (!FormRules.optionalPattern(phone, PHONE)) put(1, Label.form_error_phone)
            }
            FormExample.DROPDOWN -> if (flag && !FormRules.validText(text)) put(0, Label.form_error_required)
            FormExample.SINGLE -> if (!FormRules.validText(text)) put(0, Label.form_error_required)
            FormExample.PASSWORD -> if (!FormRules.validText(text, minLength = 8, optional = true)) {
                put(0, Label.form_error_password)
            }
            else -> Unit
        }
    }

    /**
     * 隐藏时保留编辑草稿，提交副本排除未启用的自定义值。
     * @param type 控件类型
     * @return 当前选项对应的提交值
     */
    fun forSubmission(type: FormExample): FieldSamples =
        when {
            type == FormExample.DROPDOWN && !flag -> copy(text = "")
            type == FormExample.MIXED && !flag -> copy(count = 1, number = 0.4f)
            else -> this
        }

    /** @return 追加空白行后的草稿，已有行保留原始标识 */
    fun addRow(): FieldSamples {
        val id = (rows.keys.maxOrNull() ?: 0) + 1
        return copy(rows = rows + (id to ""))
    }

    /**
     * 复选组增删选中项。
     * @param item 选项下标
     * @param selected 目标选中状态
     * @return 更新后的草稿
     */
    fun select(item: Int, selected: Boolean): FieldSamples =
        copy(checked = if (selected) checked + item else checked - item)
}

/** 示例手机号使用十一位数字。 */
private val PHONE = Regex("[0-9]{11}")

/** 整页示例按控件类型保存独立草稿。 */
internal typealias GuideDraft = Map<FormExample, FieldSamples>

/**
 * 组合弹层自行校验，整页仅校验直接展示的字段。
 * @param draft 整页草稿
 * @return 按展示顺序排列的分组错误
 */
internal fun guideErrors(draft: GuideDraft): Map<FormExample, Map<Int, Int>> = buildMap {
    FormExample.pageFields.forEach { type ->
        val errors = (draft[type] ?: FieldSamples()).errors(type)
        if (errors.isNotEmpty()) put(type, errors)
    }
}

/**
 * 普通字段的默认值用缺省键表达，组合弹层保留确认标记。
 * @param type 控件类型
 * @param sample 当前输入或清理隐藏字段后的值
 * @return 编辑与保存共用的草稿表示
 */
internal fun GuideDraft.withSample(type: FormExample, sample: FieldSamples): GuideDraft =
    if (type != FormExample.MIXED && sample == FieldSamples()) this - type else this + (type to sample)

/** @return 清理隐藏输入并消除冗余默认键的保存基准 */
internal fun GuideDraft.forSubmission(): GuideDraft = entries.fold(emptyMap()) { result, (type, sample) ->
    result.withSample(type, sample.forSubmission(type))
}
