package com.joker.defthand.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库迁移集合。
 *
 * 数据库构建时开启了破坏性迁移兜底，但**只提升版本号而不提供迁移会清空整库**：
 * 订阅索引表 `rule_subs_item` 一旦被清空，订阅列表会变空（订阅正文文件仍在磁盘上但不被索引）。
 * 因此任何版本提升都必须同时提供对应迁移。
 *
 * @author Joker.X
 */

/**
 * 2 → 3：快照表增加全保真节点 JSON 列。
 *
 * 旧快照没有该列，读取时为 null，页面据此提示「该快照为旧格式，无法试匹配」；
 * 订阅索引与规则配置表不受影响。
 *
 * @author Joker.X
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rule_snapshot ADD COLUMN node_json TEXT")
    }
}

/**
 * 3 → 4：触发记录表增加执行结果与执行耗时列。
 *
 * 历史记录只保存成功的动作，因此旧行按成功补齐；耗时没有历史值，按 0 补齐。
 * 成功率统计以升级后的真实执行结果为准。
 *
 * @author Joker.X
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rule_action_log ADD COLUMN success INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE rule_action_log ADD COLUMN cost_ms INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * 6 → 7：步骤表增加会话列。
 *
 * 历史步骤没有会话归属，按空值补齐；空值只在按会话回看时被跳过，不影响执行记录本身。
 *
 * @author Joker.X
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ai_steps ADD COLUMN conversationId TEXT")
    }
}

/**
 * 5 → 6：消息表增加步骤耗时拆分与 Token 用量列。
 *
 * 历史消息没有拆分与用量数据，按 0 补齐；总耗时列与执行过程回看不受影响。
 *
 * @author Joker.X
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ai_messages ADD COLUMN modelMs INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ai_messages ADD COLUMN actionMs INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ai_messages ADD COLUMN inputTokens INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ai_messages ADD COLUMN outputTokens INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ai_messages ADD COLUMN cachedTokens INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * 4 → 5：新增 AI 会话表与消息表。
 *
 * 只建空表，不迁移历史步骤数据：旧 `ai_steps` 每次运行本来只保留最近一次，
 * 没有回放价值；订阅索引与规则配置表不受影响。
 *
 * 表结构必须与 Room 实体逐列一致（含可空性），否则启动时校验失败。
 *
 * @author Joker.X
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ai_conversations` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `pinnedAt` INTEGER,
                `status` INTEGER NOT NULL,
                `preview` TEXT NOT NULL,
                `messageCount` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ai_messages` (
                `id` TEXT NOT NULL,
                `conversationId` TEXT NOT NULL,
                `seq` INTEGER NOT NULL,
                `role` INTEGER NOT NULL,
                `kind` INTEGER NOT NULL,
                `content` TEXT NOT NULL,
                `reasoning` TEXT,
                `status` INTEGER NOT NULL,
                `stepIndex` INTEGER,
                `action` TEXT,
                `result` TEXT,
                `success` INTEGER,
                `imagePath` TEXT,
                `tokenCount` INTEGER NOT NULL,
                `durationMs` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_ai_messages_conversationId` " +
                "ON `ai_messages` (`conversationId`)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_ai_messages_conversationId_seq` " +
                "ON `ai_messages` (`conversationId`, `seq`)"
        )
    }
}

/**
 * 7 → 8：不提供迁移。
 *
 * 版本 8 按新版消息模型重建 AI 会话表与消息表（字段、外键与索引全部变化），
 * 开发阶段按破坏性迁移处理：不写历史迁移脚本，由 `fallbackToDestructiveMigration`
 * 在升级时重建数据库。旧会话与消息数据不保留。
 */

/**
 * 8 → 9：端侧模型补思考能力与思考开关列。
 *
 * 思考能力与 Agent 能力由后端能力声明决定，旧行按不支持补齐；
 * 思考开关默认关闭、预算 2048，与全局「默认开启深度思考」的默认值一致。
 * 其余 AI 数据（会话、消息、模型清单）保持不变。
 *
 * @author Joker.X
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ai_local_model ADD COLUMN supportThinking INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ai_local_model ADD COLUMN supportAgent INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ai_local_model_config ADD COLUMN thinkingEnabled INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ai_local_model_config ADD COLUMN thinkingBudget INTEGER NOT NULL DEFAULT 2048")
    }
}



/**
 * 9 → 10：定时任务、运行记录与子智能体会话表。
 *
 * 新增任务配置表、运行时间线表与子智能体会话表；运行记录按任务外键级联删除，子智能体会话不保留旧档案配置；历史 AI 会话与设置数据保持不变。
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS scheduled_tasks (" +
                "id TEXT NOT NULL PRIMARY KEY, " +
                "name TEXT NOT NULL, " +
                "prompt TEXT NOT NULL, " +
                "enabled INTEGER NOT NULL, " +
                "trigger_kind TEXT NOT NULL, " +
                "schedule_json TEXT NOT NULL, " +
                "misfire_policy TEXT NOT NULL, " +
                "misfire_window_minutes INTEGER NOT NULL, " +
                "quiet_hours_json TEXT NOT NULL, " +
                "delivery_mode TEXT NOT NULL, " +
                "show_running_notification INTEGER NOT NULL DEFAULT 0, " +
                "session_mode TEXT NOT NULL, " +
                "dedicated_conversation_key TEXT, " +
                "model_id TEXT, " +
                "reasoning_effort TEXT, " +
                "capabilities_json TEXT NOT NULL, " +
                "timeout_seconds INTEGER NOT NULL, " +
                "memo TEXT NOT NULL, " +
                "memo_updated_at INTEGER NOT NULL, " +
                "next_run_at INTEGER, " +
                "last_run_at INTEGER, " +
                "last_status TEXT, " +
                "last_summary TEXT NOT NULL, " +
                "consecutive_failures INTEGER NOT NULL, " +
                "auto_disabled_reason TEXT, " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_scheduled_tasks_enabled_next_run_at " +
                "ON scheduled_tasks (enabled, next_run_at)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS scheduled_task_runs (" +
                "id TEXT NOT NULL PRIMARY KEY, " +
                "task_id TEXT NOT NULL, " +
                "trigger_source TEXT NOT NULL, " +
                "scheduled_for_at INTEGER, " +
                "started_at INTEGER NOT NULL, " +
                "finished_at INTEGER, " +
                "status TEXT NOT NULL, " +
                "summary TEXT NOT NULL, " +
                "notified INTEGER NOT NULL, " +
                "archive_conversation_key TEXT, " +
                "model_label TEXT NOT NULL, " +
                "FOREIGN KEY(task_id) REFERENCES scheduled_tasks(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_scheduled_task_runs_task_id_started_at " +
                "ON scheduled_task_runs (task_id, started_at)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_scheduled_task_runs_status " +
                "ON scheduled_task_runs (status)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `subagent_sessions` (" +
                "`sessionScopeKey` TEXT NOT NULL, " +
                "`subagentId` TEXT NOT NULL, " +
                "`conversationId` TEXT, " +
                "`parentToolCallId` TEXT NOT NULL, " +
                "`description` TEXT NOT NULL, " +
                "`prompt` TEXT NOT NULL, " +
                "`readonlyMode` INTEGER NOT NULL, " +
                "`forkedContext` INTEGER NOT NULL, " +
                "`modelId` TEXT NOT NULL, " +
                "`modelDisplayName` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, " +
                "`stopReason` TEXT NOT NULL, " +
                "`transcriptJson` TEXT NOT NULL, " +
                "`stepsJson` TEXT NOT NULL, " +
                "`outputText` TEXT NOT NULL, " +
                "`errorText` TEXT, " +
                "`usageJson` TEXT NOT NULL, " +
                "`totalToolSteps` INTEGER NOT NULL, " +
                "`hasSensitiveReads` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`sessionScopeKey`, `subagentId`))"
        )
    }
}

/**
 * 10 → 11：AI 会话表增加分支来源列。
 *
 * 历史会话与分支会话没有来源记录，按空值补齐；空值会话按普通会话展示，不影响既有会话数据。
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ai_conversations ADD COLUMN parentConversationId TEXT")
    }
}

/** 全部迁移，供数据库构建时注册。 */
val AppDatabaseMigrations =
    arrayOf(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
