package com.joker.defthand.database

import androidx.room.Database
import androidx.room.RoomDatabase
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
import com.joker.defthand.feature.ai.api.database.entity.AiCloudModelEntity
import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.database.entity.AiLocalModelConfigEntity
import com.joker.defthand.feature.ai.api.database.entity.AiLocalModelEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiSettingsEntity
import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity
import com.joker.defthand.feature.ai.api.database.entity.ScheduledTaskEntity
import com.joker.defthand.feature.ai.api.database.entity.ScheduledTaskRunEntity
import com.joker.defthand.feature.ai.api.database.entity.SubagentSessionEntity
import com.joker.defthand.feature.demo.api.database.entity.DemoEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleA11yEventLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleActionLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleActivityLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSnapshotEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppGroupConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsCategoryConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGlobalGroupConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity

/**
 * 应用数据库，包含演示表与规则订阅相关表
 *
 * @author Joker.X
 */
@Database(
    entities = [
        DemoEntity::class,
        RuleSubsItemEntity::class,
        RuleSubsAppConfigEntity::class,
        RuleSubsCategoryConfigEntity::class,
        RuleSubsAppGroupConfigEntity::class,
        RuleSubsGlobalGroupConfigEntity::class,
        RuleActionLogEntity::class,
        RuleActivityLogEntity::class,
        RuleSnapshotEntity::class,
        RuleA11yEventLogEntity::class,
        AiStepEntity::class,
        AiLocalModelEntity::class,
        AiCloudModelEntity::class,
        AiLocalModelConfigEntity::class,
        AiSettingsEntity::class,
        AiConversationEntity::class,
        AiMessageEntity::class,
        ScheduledTaskEntity::class,
        ScheduledTaskRunEntity::class,
        SubagentSessionEntity::class,
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    /**
     * Demo DAO：用于演示最基础的数据库操作
     *
     * @return DemoDao
     * @author Joker.X
     */
    abstract fun demoDao(): DemoDao

    /**
     * 规则订阅 DAO：维护订阅启用、排序与更新时间
     *
     * @return RuleSubsItemDao
     * @author Joker.X
     */
    abstract fun ruleSubsItemDao(): RuleSubsItemDao

    /**
     * 订阅内应用配置 DAO
     *
     * @return RuleSubsAppConfigDao
     * @author Joker.X
     */
    abstract fun ruleSubsAppConfigDao(): RuleSubsAppConfigDao

    /**
     * 订阅内规则类别配置 DAO
     *
     * @return RuleSubsCategoryConfigDao
     * @author Joker.X
     */
    abstract fun ruleSubsCategoryConfigDao(): RuleSubsCategoryConfigDao

    /**
     * 应用规则组配置 DAO
     *
     * @return RuleSubsAppGroupConfigDao
     * @author Joker.X
     */
    abstract fun ruleSubsAppGroupConfigDao(): RuleSubsAppGroupConfigDao

    /**
     * 全局规则组配置 DAO
     *
     * @return RuleSubsGlobalGroupConfigDao
     * @author Joker.X
     */
    abstract fun ruleSubsGlobalGroupConfigDao(): RuleSubsGlobalGroupConfigDao

    /**
     * 规则触发记录 DAO
     *
     * @return RuleActionLogDao
     * @author Joker.X
     */
    abstract fun ruleActionLogDao(): RuleActionLogDao

    /**
     * 界面切换记录 DAO
     *
     * @return RuleActivityLogDao
     * @author Joker.X
     */
    abstract fun ruleActivityLogDao(): RuleActivityLogDao

    /**
     * 页面节点快照 DAO
     *
     * @return RuleSnapshotDao
     * @author Joker.X
     */
    abstract fun ruleSnapshotDao(): RuleSnapshotDao

    /**
     * 无障碍事件日志 DAO
     *
     * @return RuleA11yEventLogDao
     * @author Joker.X
     */
    abstract fun ruleA11yEventLogDao(): RuleA11yEventLogDao

    /**
     * AI 执行步骤记录 DAO
     *
     * @return AiStepDao
     * @author Joker.X
     */
    /**
     * 定时任务与运行记录 DAO。
     *
     * @return 定时任务数据访问接口
     */
    abstract fun scheduledTaskDao(): ScheduledTaskDao

    abstract fun aiStepDao(): AiStepDao

    /**
     * 端侧模型清单 DAO
     *
     * @return AiLocalModelDao
     * @author Joker.X
     */
    abstract fun aiLocalModelDao(): AiLocalModelDao

    /**
     * 云端模型 DAO
     *
     * @return AiCloudModelDao
     * @author Joker.X
     */
    abstract fun aiCloudModelDao(): AiCloudModelDao

    /**
     * 端侧模型个性化设置 DAO
     *
     * @return AiLocalModelConfigDao
     * @author Joker.X
     */
    abstract fun aiLocalModelConfigDao(): AiLocalModelConfigDao

    /**
     * AI 模式运行参数 DAO
     *
     * @return AiSettingsDao
     * @author Joker.X
     */
    abstract fun aiSettingsDao(): AiSettingsDao

    /**
     * AI 会话 DAO
     *
     * @return AiConversationDao
     * @author Joker.X
     */
    abstract fun aiConversationDao(): AiConversationDao

    /**
     * AI 消息 DAO
     *
     * @return AiMessageDao
     * @author Joker.X
     */
    abstract fun aiMessageDao(): AiMessageDao

    /**
     * 子智能体会话 DAO
     *
     * @return 子智能体会话 DAO
     */
    abstract fun subagentSessionDao(): SubagentSessionDao

    companion object {
        /** 数据库文件名 */
        const val DATABASE_NAME = "app-database"

    }
}
