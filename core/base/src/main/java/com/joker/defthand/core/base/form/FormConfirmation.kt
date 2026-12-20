package com.joker.defthand.core.base.form

/**
 * 整页表单当前等待用户确认的操作。
 */
enum class FormConfirmation {
    /** 没有待确认操作。 */
    None,

    /** 放弃未保存修改并退出编辑页。 */
    Discard,

    /** 恢复最近一次保存或加载的数据。 */
    Reset,
}
