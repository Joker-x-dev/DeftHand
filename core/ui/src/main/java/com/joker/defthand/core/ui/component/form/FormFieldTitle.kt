package com.joker.defthand.core.ui.component.form

/**
 * 为 COUI 字符串标题添加必填标记，不换行空格让星号与字段名保持在同一行。
 * @param title 不带标记的本地化标题
 * @param required 当前提交条件下是否必填
 * @return 保留原有文字样式的字段标题
 */
fun formFieldTitle(title: String, required: Boolean): String =
    if (required && title.isNotBlank() && !title.trimEnd().endsWith('*')) "$title\u00A0*" else title
