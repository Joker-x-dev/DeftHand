package com.joker.defthand.core.automation.privilege

import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.ResultReceiver
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import priv.kit.core.binder.PrivilegeBinderWrapper

/**
 * 特权 Binder 扩展。
 *
 * 特权服务把系统服务的 Binder 代理到应用进程，因此可以像 shell 一样直接执行
 * `dump` 与 `shellCommand`，无需 root。
 *
 * @author Joker.X
 */

/**
 * 执行 Binder dump 并读取输出。
 *
 * @param args dump 参数
 * @return dump 文本
 * @author Joker.X
 */
fun IBinder.dump(vararg args: String): String {
    val outputPipe = ParcelFileDescriptor.createPipe()
    val output = outputPipe[0].readTextAsync("IBinder.dump")
    try {
        dump(outputPipe[1].fileDescriptor, args)
    } catch (e: Throwable) {
        outputPipe[0].closeQuietly()
        throw e
    } finally {
        outputPipe[1].closeQuietly()
    }
    return output.get()
}

/**
 * 通过 Binder 执行 shell 命令。
 *
 * @param args 命令与参数
 * @return 执行结果
 * @author Joker.X
 */
fun IBinder.shellCommand(vararg args: String): ShellCommandResult {
    val stdoutPipe = ParcelFileDescriptor.createPipe()
    val stderrPipe = ParcelFileDescriptor.createPipe()
    val stdout = stdoutPipe[0].readTextAsync()
    val stderr = stderrPipe[0].readTextAsync()
    val resultLatch = CountDownLatch(1)
    var shellResultCode = -1
    var thrown: Throwable? = null

    try {
        val resultReceiver = object : ResultReceiver(null) {
            override fun onReceiveResult(resultCode: Int, resultData: android.os.Bundle?) {
                shellResultCode = resultCode
                resultLatch.countDown()
            }
        }
        transactShellCommand(
            out = stdoutPipe[1],
            err = stderrPipe[1],
            args = arrayOf(*args),
            resultReceiver = resultReceiver,
        )
        resultLatch.await()
    } catch (e: Throwable) {
        e.printStackTrace()
        thrown = e
        resultLatch.countDown()
    } finally {
        stdoutPipe[1].closeQuietly()
        stderrPipe[1].closeQuietly()
    }

    val result = stdout.getTextOrEmpty()
    val error = stderr.getTextOrEmpty().ifBlank { thrown?.message }
    return ShellCommandResult(
        code = shellResultCode,
        result = result,
        error = error,
    )
}

/**
 * 发起 shellCommand 事务。
 *
 * @param out 标准输出管道
 * @param err 标准错误管道
 * @param args 命令与参数
 * @param resultReceiver 执行结果回调
 * @author Joker.X
 */
private fun IBinder.transactShellCommand(
    out: ParcelFileDescriptor,
    err: ParcelFileDescriptor,
    args: Array<String>,
    resultReceiver: ResultReceiver,
) {
    val stdinPipe = ParcelFileDescriptor.createPipe()
    try {
        stdinPipe[1].closeQuietly()
        check(this is PrivilegeBinderWrapper) {
            "shellCommand 需要 PrivilegeBinderWrapper"
        }
        shellCommand(
            input = stdinPipe[0].fileDescriptor,
            output = out.fileDescriptor,
            error = err.fileDescriptor,
            args = args,
            shellCallback = null,
            resultReceiver = resultReceiver,
        )
    } finally {
        stdinPipe[0].closeQuietly()
        stdinPipe[1].closeQuietly()
    }
}

/**
 * 异步读取管道文本。
 *
 * @param threadName 读取线程名
 * @return 读取任务
 * @author Joker.X
 */
private fun ParcelFileDescriptor.readTextAsync(
    threadName: String = "IBinder.shellCommand",
): FutureTask<String> {
    val task = FutureTask {
        ParcelFileDescriptor.AutoCloseInputStream(this).bufferedReader().use { reader ->
            reader.readText()
        }
    }
    Thread(task, threadName).apply {
        isDaemon = true
        start()
    }
    return task
}

/**
 * 读取任务结果，失败时返回空串。
 *
 * @return 任务文本
 * @author Joker.X
 */
private fun FutureTask<String>.getTextOrEmpty(): String = runCatching { get() }.getOrDefault("")

/**
 * 忽略关闭异常。
 *
 * @author Joker.X
 */
private fun ParcelFileDescriptor.closeQuietly() {
    runCatching { close() }
}
