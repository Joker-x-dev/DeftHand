package com.joker.defthand.feature.ai.impl.runtime.skill

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/**
 * 技能运行时装配。
 *
 * 技能目录、安装器与发现通道都在这里装配：技能根目录只在此处由应用私有目录推导，
 * 引擎类本身不接触 Android 框架类型，因此可以用纯文件目录在 JVM 单元测试中构造。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object SkillRuntimeModule {

    /**
     * 提供技能仓库。
     *
     * 来源顺序即优先级：内置 assets 在前，安装目录在后，同名技能以内置为准。
     *
     * @param context 应用上下文
     * @param settingsState 技能启用状态
     * @return 技能仓库
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSkillRegistry(
        @ApplicationContext context: Context,
        settingsState: SkillSettingsState,
    ): SkillRegistry = SkillRegistry(
        skillCatalog = SkillCatalog(
            listOf(
                BuiltinSkillContentSource(AssetManagerSkillAssetAccess(context.assets)),
                InstalledSkillContentSource(File(context.filesDir, SkillPathGuard.SKILL_ROOT)),
            ),
        ),
        settingsState = settingsState,
    )

    /**
     * 提供技能包安装器。
     *
     * @param context 应用上下文
     * @param registry 技能仓库，用于读取内置技能标识
     * @return 技能包安装器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSkillPackageInstaller(
        @ApplicationContext context: Context,
        registry: SkillRegistry,
    ): SkillPackageInstaller = SkillPackageInstaller(
        root = File(context.filesDir, SkillPathGuard.SKILL_ROOT),
        builtinSkillIds = { registry.builtinIds() },
    )

    /**
     * 提供 GitHub 技能发现。
     *
     * @param transport GitHub 请求通道
     * @return 技能发现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSkillGitHubDiscovery(
        transport: OkHttpSkillGitHubTransport,
    ): SkillGitHubDiscovery = SkillGitHubDiscovery(transport)
}
