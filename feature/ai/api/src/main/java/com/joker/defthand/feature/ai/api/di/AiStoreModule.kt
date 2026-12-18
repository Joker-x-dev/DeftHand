package com.joker.defthand.feature.ai.api.di

import com.joker.defthand.feature.ai.api.database.AiCloudModelDataSource
import com.joker.defthand.feature.ai.api.file.AiImageDataSource
import com.joker.defthand.feature.ai.api.file.AiImageDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiCloudModelDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiConversationDataSource
import com.joker.defthand.feature.ai.api.database.AiConversationDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiLocalModelConfigDataSource
import com.joker.defthand.feature.ai.api.database.AiLocalModelConfigDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiLocalModelDataSource
import com.joker.defthand.feature.ai.api.database.AiLocalModelDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiMessageDataSource
import com.joker.defthand.feature.ai.api.database.AiMessageDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiSettingsDataSource
import com.joker.defthand.feature.ai.api.database.AiSettingsDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiStepDataSource
import com.joker.defthand.feature.ai.api.database.AiStepDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiAgentDefaultsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiAgentDefaultsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettingsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiFloatingBallStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiFloatingBallStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiIslandStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiIslandStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiPipStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiPipStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiProviderConfigStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiProviderConfigStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiReplySuggestionStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiReplySuggestionStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiSkillSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiSkillSettingsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettingsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.database.SubagentSessionDataSource
import com.joker.defthand.feature.ai.api.database.SubagentSessionDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.SubagentSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.SubagentSettingsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.repository.SubagentSessionRepository
import com.joker.defthand.feature.ai.api.repository.SubagentSessionRepositoryImpl
import com.joker.defthand.feature.ai.api.datastore.AiTaskVerifyStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiTaskVerifyStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettingsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.McpServerConfigStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.McpServerConfigStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettingsStoreDataSourceImpl
import com.joker.defthand.feature.ai.api.datastore.McpServerSecretStore
import com.joker.defthand.feature.ai.api.datastore.McpServerSecretStoreImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * AI 模块存储与推理引擎绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库；推理引擎以契约形式对外提供。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class AiStoreModule {

    /**
     * 绑定AI 灵动岛外观数据源。
     *
     * @param impl AI 灵动岛外观数据源实现
     * @return AI 灵动岛外观数据源契约
     * @author Joker.X
     */
    /**
     * 绑定会话截图文件数据源。
     *
     * @param impl 截图文件数据源实现
     * @return 截图文件数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiImageDataSource(impl: AiImageDataSourceImpl): AiImageDataSource

    @Binds
    @Singleton
    abstract fun bindAiIslandStoreDataSource(impl: AiIslandStoreDataSourceImpl): AiIslandStoreDataSource

    /**
     * 绑定悬浮球开关与停靠位置数据源。
     *
     * @param impl 悬浮球本地数据源实现
     * @return 悬浮球本地数据源契约
     */
    @Binds
    @Singleton
    abstract fun bindAiFloatingBallStoreDataSource(impl: AiFloatingBallStoreDataSourceImpl): AiFloatingBallStoreDataSource

    /**
     * 绑定模型供应商配置数据源。
     *
     * @param impl 模型供应商配置数据源实现
     * @return 模型供应商配置数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiProviderConfigStoreDataSource(
        impl: AiProviderConfigStoreDataSourceImpl,
    ): AiProviderConfigStoreDataSource

    /**
     * 绑定AI 任务完成校验开关数据源。
     *
     * @param impl AI 任务完成校验开关数据源实现
     * @return AI 任务完成校验开关数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiTaskVerifyStoreDataSource(impl: AiTaskVerifyStoreDataSourceImpl): AiTaskVerifyStoreDataSource

    /**
     * 绑定小窗开关数据源。
     *
     * @param impl MMKV 实现
     * @return 小窗开关数据源
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiPipStoreDataSource(impl: AiPipStoreDataSourceImpl): AiPipStoreDataSource

    /**
     * 绑定新建配置默认值数据源。
     *
     * @param impl 新建配置默认值数据源实现
     * @return 新建配置默认值数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiAgentDefaultsStoreDataSource(
        impl: AiAgentDefaultsStoreDataSourceImpl,
    ): AiAgentDefaultsStoreDataSource

    /**
     * 绑定会话标题设置数据源。
     *
     * @param impl 会话标题设置数据源实现
     * @return 会话标题设置数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiConversationTitleSettingsStoreDataSource(
        impl: AiConversationTitleSettingsStoreDataSourceImpl,
    ): AiConversationTitleSettingsStoreDataSource

    /** 绑定 AI 生图设置数据源。 */
    @Binds
    @Singleton
    abstract fun bindImageGenSettingsStoreDataSource(
        impl: ImageGenSettingsStoreDataSourceImpl,
    ): ImageGenSettingsStoreDataSource

    /** 绑定 AI 生图凭据数据源。 */
    @Binds
    @Singleton
    abstract fun bindImageGenCredentialsStoreDataSource(
        impl: ImageGenCredentialsStoreDataSourceImpl,
    ): ImageGenCredentialsStoreDataSource

    /**
     * 绑定推荐回复开关数据源。
     *
     * @param impl 推荐回复开关数据源实现
     * @return 推荐回复开关数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiReplySuggestionStoreDataSource(
        impl: AiReplySuggestionStoreDataSourceImpl,
    ): AiReplySuggestionStoreDataSource

    /**
     * 绑定工具目录设置数据源。
     *
     * @param impl 工具目录设置数据源实现
     * @return 工具目录设置数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiToolCatalogStoreDataSource(
        impl: AiToolCatalogStoreDataSourceImpl,
    ): AiToolCatalogStoreDataSource

    /**
     * 绑定 MCP 服务器配置数据源。
     *
     * @param impl MCP 服务器配置数据源实现
     * @return MCP 服务器配置数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindMcpServerConfigStoreDataSource(
        impl: McpServerConfigStoreDataSourceImpl,
    ): McpServerConfigStoreDataSource

    /**
     * 绑定 MCP 凭据安全存储。
     *
     * @param impl Android Keystore 密文存储实现
     * @return MCP 凭据安全存储契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindMcpServerSecretStore(impl: McpServerSecretStoreImpl): McpServerSecretStore

    /**
     * 绑定技能设置数据源。
     *
     * @param impl 技能设置数据源实现
     * @return 技能设置数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiSkillSettingsStoreDataSource(
        impl: AiSkillSettingsStoreDataSourceImpl,
    ): AiSkillSettingsStoreDataSource

    /**
     * 绑定子智能体设置数据源。
     *
     * @param impl 子智能体设置数据源实现
     * @return 子智能体设置数据源契约
     */
    @Binds
    @Singleton
    abstract fun bindSubagentSettingsStoreDataSource(
        impl: SubagentSettingsStoreDataSourceImpl,
    ): SubagentSettingsStoreDataSource

    /**
     * 绑定子智能体会话数据源。
     *
     * @param impl 子智能体会话数据源实现
     * @return 子智能体会话数据源契约
     */
    @Binds
    @Singleton
    abstract fun bindSubagentSessionDataSource(
        impl: SubagentSessionDataSourceImpl,
    ): SubagentSessionDataSource

    /**
     * 绑定子智能体会话仓库。
     *
     * @param impl 子智能体会话仓库实现
     * @return 子智能体会话仓库契约
     */
    @Binds
    @Singleton
    abstract fun bindSubagentSessionRepository(
        impl: SubagentSessionRepositoryImpl,
    ): SubagentSessionRepository

    /**
     * 绑定语音设置数据源。
     *
     * @param impl 语音设置数据源实现
     * @return 语音设置数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiSpeechSettingsStoreDataSource(
        impl: AiSpeechSettingsStoreDataSourceImpl,
    ): AiSpeechSettingsStoreDataSource

    /**
     * 绑定网页工具设置数据源。
     *
     * @param impl 网页工具设置数据源实现
     * @return 网页工具设置数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiWebToolSettingsStoreDataSource(
        impl: AiWebToolSettingsStoreDataSourceImpl,
    ): AiWebToolSettingsStoreDataSource

    /**
     * 绑定语音凭据数据源。
     *
     * @param impl 语音凭据数据源实现
     * @return 语音凭据数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiSpeechCredentialsStoreDataSource(
        impl: AiSpeechCredentialsStoreDataSourceImpl,
    ): AiSpeechCredentialsStoreDataSource

    /**
     * 绑定云端模型数据源。
     *
     * @param impl 云端模型数据源实现
     * @return 云端模型数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiCloudModelDataSource(impl: AiCloudModelDataSourceImpl): AiCloudModelDataSource

    /**
     * 绑定端侧模型数据源。
     *
     * @param impl 端侧模型数据源实现
     * @return 端侧模型数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiLocalModelDataSource(impl: AiLocalModelDataSourceImpl): AiLocalModelDataSource

    /**
     * 绑定端侧模型个性化设置数据源。
     *
     * @param impl 端侧模型个性化设置数据源实现
     * @return 端侧模型个性化设置数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiLocalModelConfigDataSource(impl: AiLocalModelConfigDataSourceImpl): AiLocalModelConfigDataSource

    /**
     * 绑定AI 运行参数数据源。
     *
     * @param impl AI 运行参数数据源实现
     * @return AI 运行参数数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiSettingsDataSource(impl: AiSettingsDataSourceImpl): AiSettingsDataSource

    /**
     * 绑定AI 步骤记录数据源。
     *
     * @param impl AI 步骤记录数据源实现
     * @return AI 步骤记录数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiStepDataSource(impl: AiStepDataSourceImpl): AiStepDataSource

    /**
     * 绑定AI 会话数据源。
     *
     * @param impl AI 会话数据源实现
     * @return AI 会话数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiConversationDataSource(impl: AiConversationDataSourceImpl): AiConversationDataSource

    /**
     * 绑定AI 消息数据源。
     *
     * @param impl AI 消息数据源实现
     * @return AI 消息数据源契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiMessageDataSource(impl: AiMessageDataSourceImpl): AiMessageDataSource
}