package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.model.BuiltinTool.*

/**
 * 领域工具定义，界面开关、模型参数和执行路由共用同一份映射。
 * @property id 模型函数名
 * @property title 中文名称
 * @property summary 面向用户的功能说明
 * @property discriminator 选择子操作的参数
 * @property selectors 子操作与底层执行标识的映射
 */
internal enum class ModelToolGroup(
    val id: String,
    val title: String,
    val summary: String,
    val discriminator: String,
    val selectors: Map<String, BuiltinTool>,
) {
    /** 设备与应用状态。 */
    DEVICE_INFO("device_info", "设备信息", "查看网络、亮度、音量、系统设置和应用资源占用", "target", mapOf(
        "status" to DEVICE_STATUS, "network" to NETWORK_INFO, "app" to INSPECT_APP,
        "flashlight" to GET_FLASHLIGHT, "display" to GET_DISPLAY_STATE, "sound" to GET_SOUND_STATE,
        "switch" to GET_DEVICE_STATE, "hotspot" to GET_HOTSPOT, "top_memory" to TOP_MEMORY_APPS,
        "top_storage" to TOP_STORAGE_APPS, "setting" to GET_SETTING, "logcat" to GET_LOGCAT,
    )),
    /** 设备控制与系统修改。 */
    DEVICE_CONTROL("device_control", "设备控制", "调节音量与亮度，控制手电筒、网络、应用和系统设置", "action", mapOf(
        "volume" to SET_VOLUME, "media" to MEDIA_CONTROL, "flashlight" to SET_FLASHLIGHT,
        "brightness" to SET_BRIGHTNESS, "screen_timeout" to SET_SCREEN_TIMEOUT,
        "sound_mode" to SET_SOUND_MODE, "dnd" to SET_DO_NOT_DISTURB, "hotspot" to SET_HOTSPOT,
        "switch" to SET_DEVICE_STATE, "setting" to SET_SETTING, "app_state" to APP_STATE_CONTROL,
    )),
    /** 系统时钟。 */
    ALARM("alarm", "闹钟与计时器", "设置和查看闹钟、倒计时", "action", mapOf(
        "list_alarms" to LIST_ALARMS, "list_timers" to LIST_ACTIVE_TIMERS,
        "create_alarm" to SET_ALARM, "create_timer" to SET_TIMER,
    )),
    /** 可检索的个人数据来源。 */
    PERSONAL_SEARCH("personal_search", "通知查询", "读取当前通知或查找历史通知", "source", mapOf(
        "notification_history" to SEARCH_NOTIFICATION_HISTORY, "active_notifications" to RECENT_NOTIFICATIONS,
    )),
    /** 个人活动。 */
    PERSONAL_ACTIVITY("personal_activity", "个人活动", "查询应用使用情况、位置、健康摘要与设备环境", "kind", mapOf(
        "app_usage" to APP_USAGE_SUMMARY, "recent_apps" to RECENT_APP_ACTIVITY, "health" to GET_HEALTH_SUMMARY,
        "location" to GET_CURRENT_LOCATION, "environment" to GET_DEVICE_ENVIRONMENT,
    )),
    /** 敏感凭据读取。 */
    READ_CREDENTIALS("read_credentials", "读取凭据", "读取短信验证码或已保存的无线网络密码", "kind", mapOf(
        "sms_code" to READ_SMS_CODE, "wifi" to WIFI_CREDENTIALS,
    ));

    /** 领域内原有动作，持久化时保留单项禁用记录。 */
    val actions = selectors.values.toList()

    /** 动作到选择值的反向索引。 */
    val selectorById = selectors.entries.associate { it.value.id to it.key }

    companion object {
        /**
         * 旧版按动作禁用，新版按领域禁用，执行目录统一解析成动作集合。
         * @param disabled 持久化禁用名称
         * @return 包含所有受影响动作的集合
         */
        fun disabledActions(disabled: Collection<String>): Set<String> = buildSet {
            for (id in disabled) {
                val domain = byId[id]
                if (domain == null) add(id) else domain.actions.forEach { add(it.id) }
            }
        }

        /**
         * 仅在整个领域都关闭时合并，保留历史单项禁用与外部工具。
         * @param disabled 关闭的动作名
         * @return 稳定的持久化开关集合
         */
        fun switchIds(disabled: Collection<String>): List<String> {
            val result = disabled.toMutableSet()
            for (domain in entries) {
                val ids = domain.actions.map { it.id }
                if (result.containsAll(ids)) {
                    result.removeAll(ids.toSet())
                    result.add(domain.id)
                }
            }
            return result.sorted()
        }

        /** 按模型入口查找中文名称。 */
        val byId = entries.associateBy { it.id }

        /** 单项设置对应的模型入口，禁止同一动作被多个入口重复统计。 */
        val byAction = buildMap<String, ModelToolGroup> {
            for (group in ModelToolGroup.entries) {
                for (action in group.actions) check(put(action.id, group) == null)
            }
        }
    }
}
