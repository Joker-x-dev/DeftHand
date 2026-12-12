// Shizuku 外部启动桥接服务
// 运行于 Shizuku 提供的进程中，把手动 shell 命令转交给特权启动器执行。
package com.joker.defthand.core.automation.privilege.shizuku;

import android.os.ParcelFileDescriptor;
import android.os.ResultReceiver;

interface IPrivilegeShizukuStartService {
    void start(
        String commandLine,
        in ParcelFileDescriptor stdout,
        in ParcelFileDescriptor stderr,
        in ResultReceiver resultReceiver
    ) = 1;
    void destroy() = 16777114;
}
