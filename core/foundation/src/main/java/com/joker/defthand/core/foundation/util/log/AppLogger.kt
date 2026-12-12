package com.joker.defthand.core.foundation.util.log

import android.content.Intent
import android.os.Bundle
import timber.log.Timber

/**
 * 规则引擎日志输出。
 *
 * 引擎运行在无障碍服务的独立线程中，日志统一经 Timber 输出并附带线程名，便于排查
 * 匹配与动作执行链路。
 *
 * @author Joker.X
 */
object AppLogger {

    /**
     * 输出调试日志。
     *
     * @param args 日志片段，[Throwable] 会展开为堆栈
     * @author Joker.X
     */
    fun d(vararg args: Any?) {
        Timber.d(buildMessage(args))
    }

    /**
     * 输出错误日志。
     *
     * @param args 日志片段，[Throwable] 会展开为堆栈
     * @author Joker.X
     */
    fun e(vararg args: Any?) {
        Timber.e(buildMessage(args))
    }

    /**
     * 拼接日志文本并附带线程名。
     *
     * @param args 日志片段
     * @return 最终日志文本
     * @author Joker.X
     */
    private fun buildMessage(args: Array<out Any?>): String {
        return buildString {
            append('[')
            append(Thread.currentThread().name)
            append("] ")
            args.forEachIndexed { index, arg ->
                if (index > 0) append(", ")
                append(stringify(arg))
            }
        }
    }

    /**
     * 将日志片段转换为可读文本。
     *
     * @param arg 日志片段
     * @return 文本表示
     * @author Joker.X
     */
    private fun stringify(arg: Any?): String = when (arg) {
        is Bundle -> arg.keySet().joinToString(prefix = "Bundle{", postfix = "}") { key ->
            @Suppress("DEPRECATION")
            "$key=${arg.get(key)}"
        }

        is Intent -> buildString {
            append("Intent{")
            arg.action?.let { append("action=$it,") }
            arg.data?.let { append("data=$it,") }
            arg.type?.let { append("type=$it,") }
            append("}")
        }

        is Throwable -> arg.stackTraceToString()

        else -> arg.toString()
    }
}
