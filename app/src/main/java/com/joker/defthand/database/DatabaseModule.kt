package com.joker.defthand.database

import android.content.Context
import androidx.room.Room
import com.joker.defthand.database.AppDatabase
import com.joker.defthand.database.AppDatabaseMigrations
import com.joker.defthand.feature.ai.api.database.dao.AiCloudModelDao
import com.joker.defthand.feature.ai.api.database.dao.AiConversationDao
import com.joker.defthand.feature.ai.api.database.dao.AiLocalModelConfigDao
import com.joker.defthand.feature.ai.api.database.dao.AiLocalModelDao
import com.joker.defthand.feature.ai.api.database.dao.AiMessageDao
import com.joker.defthand.feature.ai.api.database.dao.AiSettingsDao
import com.joker.defthand.feature.ai.api.database.dao.AiStepDao
import com.joker.defthand.feature.ai.api.database.dao.ScheduledTaskDao
import com.joker.defthand.feature.ai.api.database.dao.SubagentSessionDao
import com.joker.defthand.feature.demo.api.database.dao.DemoDao
import com.joker.defthand.feature.rule.api.database.dao.RuleA11yEventLogDao
import com.joker.defthand.feature.rule.api.database.dao.RuleActionLogDao
import com.joker.defthand.feature.rule.api.database.dao.RuleActivityLogDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSnapshotDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsAppConfigDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsAppGroupConfigDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsCategoryConfigDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsGlobalGroupConfigDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsItemDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 数据库模块
 * 负责提供数据库实例及相关DAO的依赖注入
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /**
     * 提供数据库实例
     *
     * 开发阶段不维护迁移脚本，结构变化时由 destructive 回退重建数据库。
     *
     * @param context 应用上下文
     * @return 应用数据库实例
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context
    ): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DATABASE_NAME
        )
            .addMigrations(*AppDatabaseMigrations)
            .fallbackToDestructiveMigration()
            .build()
    }

    /**
     * 提供 Demo DAO
     *
     * @param database Room 数据库
     * @return Demo DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideDemoDao(database: AppDatabase): DemoDao {
        return database.demoDao()
    }

    /**
     * 提供规则订阅 DAO
     *
     * @param database Room 数据库
     * @return 规则订阅 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleSubsItemDao(database: AppDatabase): RuleSubsItemDao {
        return database.ruleSubsItemDao()
    }

    /**
     * 提供规则触发记录 DAO
     *
     * @param database Room 数据库
     * @return 触发记录 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleActionLogDao(database: AppDatabase): RuleActionLogDao {
        return database.ruleActionLogDao()
    }

    /**
     * 提供界面切换记录 DAO
     *
     * @param database Room 数据库
     * @return 界面切换记录 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleActivityLogDao(database: AppDatabase): RuleActivityLogDao {
        return database.ruleActivityLogDao()
    }

    /**
     * 提供无障碍事件日志 DAO
     *
     * @param database Room 数据库
     * @return 事件日志 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleA11yEventLogDao(database: AppDatabase): RuleA11yEventLogDao {
        return database.ruleA11yEventLogDao()
    }

    /**
     * 提供页面节点快照 DAO
     *
     * @param database Room 数据库
     * @return 快照 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleSnapshotDao(database: AppDatabase): RuleSnapshotDao {
        return database.ruleSnapshotDao()
    }

    /**
     * 提供订阅内应用配置 DAO
     *
     * @param database Room 数据库
     * @return 应用配置 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleSubsAppConfigDao(database: AppDatabase): RuleSubsAppConfigDao {
        return database.ruleSubsAppConfigDao()
    }

    /**
     * 提供订阅内规则类别配置 DAO
     *
     * @param database Room 数据库
     * @return 类别配置 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleSubsCategoryConfigDao(database: AppDatabase): RuleSubsCategoryConfigDao {
        return database.ruleSubsCategoryConfigDao()
    }

    /**
     * 提供应用规则组配置 DAO
     *
     * @param database Room 数据库
     * @return 应用规则组配置 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleSubsAppGroupConfigDao(database: AppDatabase): RuleSubsAppGroupConfigDao {
        return database.ruleSubsAppGroupConfigDao()
    }

    /**
     * 提供全局规则组配置 DAO
     *
     * @param database Room 数据库
     * @return 全局规则组配置 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRuleSubsGlobalGroupConfigDao(database: AppDatabase): RuleSubsGlobalGroupConfigDao {
        return database.ruleSubsGlobalGroupConfigDao()
    }

    /**
     * 提供 AI 执行步骤记录 DAO
     *
     * @param database Room 数据库
     * @return Step DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiStepDao(database: AppDatabase): AiStepDao {
        return database.aiStepDao()
    }

    /**
     * 提供端侧模型清单 DAO
     *
     * @param database Room 数据库
     * @return 模型清单 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiLocalModelDao(database: AppDatabase): AiLocalModelDao {
        return database.aiLocalModelDao()
    }

    /**
     * 提供云端模型 DAO
     *
     * @param database Room 数据库
     * @return 云端模型 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiCloudModelDao(database: AppDatabase): AiCloudModelDao {
        return database.aiCloudModelDao()
    }

    /**
     * 提供端侧模型个性化设置 DAO
     *
     * @param database Room 数据库
     * @return 个性化设置 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiLocalModelConfigDao(database: AppDatabase): AiLocalModelConfigDao {
        return database.aiLocalModelConfigDao()
    }

    /**
     * 提供 AI 模式运行参数 DAO
     *
     * @param database Room 数据库
     * @return 运行参数 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiSettingsDao(database: AppDatabase): AiSettingsDao {
        return database.aiSettingsDao()
    }

    /**
     * 提供 AI 会话 DAO
     *
     * @param database Room 数据库
     * @return 会话 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiConversationDao(database: AppDatabase): AiConversationDao {
        return database.aiConversationDao()
    }

    /**
     * 提供 AI 消息 DAO
     *
     * @param database Room 数据库
     * @return 消息 DAO
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiMessageDao(database: AppDatabase): AiMessageDao {
        return database.aiMessageDao()
    }

    /**
     * 提供定时任务 DAO
     *
     * @param database Room 数据库
     * @return 定时任务 DAO
     */
    @Provides
    @Singleton
    fun provideScheduledTaskDao(database: AppDatabase): ScheduledTaskDao {
        return database.scheduledTaskDao()
    }

    /**
     * 提供子智能体会话 DAO
     *
     * @param database Room 数据库
     * @return 子智能体会话 DAO
     */
    @Provides
    @Singleton
    fun provideSubagentSessionDao(database: AppDatabase): SubagentSessionDao {
        return database.subagentSessionDao()
    }
}
