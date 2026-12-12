package com.joker.defthand.core.automation.privilege.shizuku

import android.os.ParcelFileDescriptor
import android.os.ResultReceiver
import androidx.annotation.Keep
import kotlin.system.exitProcess
import priv.kit.core.PrivilegeExternalStartupHost

/**
 * Shizuku 外部启动桥接服务。
 *
 * Shizuku 会在独立进程中实例化本类，把应用传来的启动命令交给特权启动器执行，
 * 从而借助 Shizuku 的权限拉起特权服务。
 *
 * @author Joker.X
 */
class PrivilegeShizukuStartService @Keep constructor() : IPrivilegeShizukuStartService.Stub() {

    private val host = PrivilegeExternalStartupHost()

    override fun start(
        commandLine: String,
        stdout: ParcelFileDescriptor,
        stderr: ParcelFileDescriptor,
        resultReceiver: ResultReceiver,
    ) {
        host.start(
            commandLine = commandLine,
            stdout = stdout,
            stderr = stderr,
            resultReceiver = resultReceiver,
        )
    }

    override fun destroy() {
        host.close()
        exitProcess(0)
    }
}
