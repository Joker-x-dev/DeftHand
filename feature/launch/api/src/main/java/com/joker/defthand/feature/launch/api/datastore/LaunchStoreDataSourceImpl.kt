package com.joker.defthand.feature.launch.api.datastore

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 基于 MMKV 的启动流程数据源
 *
 * 单个布尔量不值得占用数据库列；标记放在 noBackupFilesDir 的独立文件里，
 * 不进入系统云备份。卸载重装后标记随应用数据一起消失，首次启动能重新展示引导页。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
class LaunchStoreDataSourceImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LaunchStoreDataSource {

    private companion object {
        /** 引导页已展示标记文件名。 */
        const val FILE_GUIDE_SHOWN = "launch_guide_shown"
    }

    override suspend fun readGuideShown(): Boolean = withContext(Dispatchers.IO) {
        guideFlagFile().exists()
    }

    override suspend fun writeGuideShown() {
        withContext(Dispatchers.IO) {
            val file = guideFlagFile()
            file.parentFile?.mkdirs()
            file.writeText("1")
        }
    }

    /**
     * 引导标记文件；noBackupFilesDir 不参与系统备份。
     *
     * @return 标记文件
     * @author Joker.X
     */
    private fun guideFlagFile(): File = File(context.noBackupFilesDir, FILE_GUIDE_SHOWN)
}
