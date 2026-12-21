package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

/**
 * Skydive 协议异常基类。
 *
 * @param message 异常描述
 * @param code 协议错误码
 * @author Joker.X
 */
internal open class SkydiveException(message: String, val code: String? = null) : Exception(message)

/**
 * 本地命令解码失败异常，仅该异常会被转换为失败回执。
 *
 * @param message 解码失败原因
 * @author Joker.X
 */
internal class SkydiveInvalidCommand(message: String) : SkydiveException(message)

/**
 * 服务端事件异常，保留错误分类结果。
 *
 * @param message 脱敏后的异常描述
 * @param code 协议错误码
 * @author Joker.X
 */
internal class SkydiveServiceException(message: String, code: String? = null) : SkydiveException(message, code)
