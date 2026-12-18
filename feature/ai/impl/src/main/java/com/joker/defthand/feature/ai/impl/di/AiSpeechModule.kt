package com.joker.defthand.feature.ai.impl.di

import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechOssUploader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 语音运行时依赖模块。
 *
 * 提供没有注入构造器的语音辅助组件；千问文件转写上传器持有本地待清理记录存储，
 * 全应用共享同一实例以保证待清理记录串行读写。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AiSpeechModule {

    /**
     * 提供千问文件转写使用的 OSS 上传与清理组件。
     *
     * @return OSS 上传与清理组件
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSpeechOssUploader(): AiSpeechOssUploader = AiSpeechOssUploader()
}
