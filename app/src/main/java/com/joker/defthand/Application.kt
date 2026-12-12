package com.joker.defthand

import android.app.Application
import android.content.Context
import com.joker.defthand.bootstrap.AppBootstrapper
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * 全局 Application。
 *
 * 只负责解除隐藏 API 限制并按序执行启动引导器，具体初始化逻辑分布在
 * `bootstrap` 目录下的各引导器中。
 *
 * @author Joker.X
 */
@HiltAndroidApp
class Application : Application() {

    /** 启动引导器列表，按依赖顺序执行。 */
    @Inject
    @JvmSuppressWildcards
    lateinit var bootstrappers: List<AppBootstrapper>

    /**
     * 解除隐藏 API 限制。
     *
     * 规则引擎需要访问隐藏系统 API，须在上下文挂载阶段完成。
     *
     * @param base 基础上下文
     * @author Joker.X
     */
    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            HiddenApiBypass.addHiddenApiExemptions("L")
        }
    }

    /**
     * 执行启动引导流程。
     *
     * @author Joker.X
     */
    override fun onCreate() {
        super.onCreate()
        bootstrappers.forEach { it.boot(this) }
    }
}
