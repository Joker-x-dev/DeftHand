package com.joker.defthand.feature.voicecontrol.impl.di

import com.joker.defthand.feature.voicecontrol.api.repository.VoiceControlPreferencesRepository
import com.joker.defthand.feature.voicecontrol.impl.data.VoiceControlPreferencesRepositoryImpl
import com.joker.defthand.feature.voicecontrol.impl.data.VoiceControlStoreDataSource
import com.joker.defthand.feature.voicecontrol.impl.data.VoiceControlStoreDataSourceImpl
import com.joker.defthand.feature.voicecontrol.impl.data.auth.AndroidKeystoreCredentialStore
import com.joker.defthand.feature.voicecontrol.impl.data.auth.ChatGptAuthRepositoryImpl
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlAuthRepository
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlCredentialStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 语音操控模块存储绑定。
 *
 * 偏好仓库与本地数据源只在本模块内可见，跨模块通过契约仓库访问。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class VoiceControlModule {

    /**
     * 绑定语音操控偏好仓库实现。
     *
     * @param impl 偏好仓库实现
     * @return 偏好仓库契约
     */
    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(
        impl: VoiceControlPreferencesRepositoryImpl,
    ): VoiceControlPreferencesRepository

    /**
     * 绑定语音操控本地偏好数据源实现。
     *
     * @param impl 本地偏好数据源实现
     * @return 本地偏好数据源契约
     */
    @Binds
    abstract fun bindStoreDataSource(
        impl: VoiceControlStoreDataSourceImpl,
    ): VoiceControlStoreDataSource

    /**
     * 绑定 ChatGPT 账号仓库实现。
     *
     * @param impl 账号仓库实现
     * @return 账号仓库契约
     */
    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        impl: ChatGptAuthRepositoryImpl,
    ): VoiceControlAuthRepository

    /**
     * 绑定账号凭据加密存储实现。
     *
     * @param impl AndroidKeyStore 凭据存储实现
     * @return 凭据存储契约
     */
    @Binds
    @Singleton
    abstract fun bindCredentialStore(
        impl: AndroidKeystoreCredentialStore,
    ): VoiceControlCredentialStore
}
