package com.joker.defthand.core.state.di

import com.joker.defthand.core.foundation.scope.appScope
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

/**
 * 应用状态模块，提供应用级协程作用域
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object AppStateModule {

    /**
     * 提供应用级别的协程作用域
     *
     * 与 [appScope] 使用同一实例，保证注入侧与进程级单例共享一个作用域；
     * SupervisorJob 确保子协程失败不会终止整个作用域。
     *
     * @return 应用级 CoroutineScope
     * @author Joker.X
     */
    @ApplicationScope
    @Singleton
    @Provides
    fun providesApplicationScope(): CoroutineScope = appScope
}

/**
 * 应用级协程作用域限定符
 *
 * @author Joker.X
 */
@Retention(AnnotationRetention.RUNTIME)
@Qualifier
annotation class ApplicationScope
