package com.joker.defthand.feature.rule.api.file

/**
 * 订阅文件选择器可接受的文件类型。
 *
 * 订阅正文是 JSON5 文本，但不同来源的文件扩展名与 MIME 类型并不统一，
 * 因此同时声明 JSON、JSON5、纯文本与二进制流，避免部分文件在选择器里不可见。
 *
 * @author Joker.X
 */
val SubscriptionMimeTypes = arrayOf(
    "application/json",
    "application/json5",
    "text/plain",
    "application/octet-stream",
)
