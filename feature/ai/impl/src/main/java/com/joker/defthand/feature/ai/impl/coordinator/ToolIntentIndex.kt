package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.impl.model.BuiltinTool

/**
 * 本地用途索引。枚举穷举强制新增工具同时提供日常表达，词条不进入模型上下文。
 * @return 以竖线分隔的同义表达
 */
private fun BuiltinTool.phrases(): String = when (this) {
    BuiltinTool.OBSERVE_SCREEN -> "看看屏幕|识别界面|操作应用|屏幕上有什么"
    BuiltinTool.ASK_EXPLORER -> "找按钮|查找控件"
    BuiltinTool.RELEASE_GUI -> "停止操作手机|停止控制手机"
    BuiltinTool.TAP -> "点一下|点按"
    BuiltinTool.TAP_AREA -> "点击指定区域|点击坐标"
    BuiltinTool.TAP_ELEMENT -> "点这个按钮|点击控件"
    BuiltinTool.CLICK_SEQUENCE -> "连点|连续点"
    BuiltinTool.LONG_PRESS -> "按住不放|长按屏幕"
    BuiltinTool.LONG_PRESS_ELEMENT -> "按住这个按钮|长按控件"
    BuiltinTool.SWIPE -> "向左滑|向右滑|向上滑|向下滑"
    BuiltinTool.SCROLL -> "往下翻|向上滚|往上翻"
    BuiltinTool.SCROLL_ELEMENT -> "滚动列表|滚动控件"
    BuiltinTool.TYPE_TEXT -> "帮我输入|输入一段文字|输入框里填"
    BuiltinTool.SET_CLIPBOARD -> "复制到剪贴板|复制到剪切板"
    BuiltinTool.GET_CLIPBOARD -> "剪贴板里|剪切板里|刚才复制"
    BuiltinTool.PRESS_KEY -> "按返回键|回到桌面|按主页键"
    BuiltinTool.WAIT -> "等几秒|稍等一下"
    BuiltinTool.WAIT_FOR_TEXT -> "等到出现|等待文字"
    BuiltinTool.WAIT_FOR_PACKAGE -> "等应用打开|等应用启动"
    BuiltinTool.OPEN_SYSTEM_PANEL -> "打开通知栏|打开快捷设置"
    BuiltinTool.GET_FLASHLIGHT -> "手电筒开着吗|手电筒状态"
    BuiltinTool.SET_FLASHLIGHT -> "打开手电|关闭手电|关掉手电|开启手电|闪光灯|照明"
    BuiltinTool.GET_SOUND_STATE -> "媒体音量|当前音量|查询音量|现在音量|声音状态|media volume|sound status|volume"
    BuiltinTool.DEVICE_STATUS -> "剩余电量|还剩多少电|电池状态"
    BuiltinTool.NETWORK_INFO -> "网络状态|网络信息|连的什么网"
    BuiltinTool.INSPECT_APP -> "应用详情|应用版本|检查应用"
    BuiltinTool.MEDIA_CONTROL -> "暂停播放|下一首|上一首|继续播放"
    BuiltinTool.TOP_MEMORY_APPS -> "占内存最多|内存排行"
    BuiltinTool.TOP_STORAGE_APPS -> "占空间最多|存储排行"
    BuiltinTool.GET_DEVICE_STATE -> "蓝牙状态|无线网络开关"
    BuiltinTool.GET_DISPLAY_STATE -> "当前亮度|查询亮度|显示状态|屏幕亮度|screen brightness|display state"
    BuiltinTool.SET_BRIGHTNESS -> "调亮|调暗|调节亮度|调高亮度|调低亮度|屏幕太暗|亮度调到"
    BuiltinTool.SET_SCREEN_TIMEOUT -> "自动锁屏时间|自动熄屏|息屏时间"
    BuiltinTool.GET_HOTSPOT -> "热点状态|热点开着吗"
    BuiltinTool.SET_ALARM -> "叫醒|设闹钟|定闹钟|闹钟|alarm"
    BuiltinTool.SET_TIMER -> "倒计时|计时器|timer"
    BuiltinTool.SET_VOLUME -> "调高音量|调低音量|音量调到|调节音量"
    BuiltinTool.WIFI_CREDENTIALS -> "无线网密码|wifi密码|无线网络密码"
    BuiltinTool.LIST_ALARMS -> "有哪些闹钟|列出闹钟|查看闹钟|查闹钟"
    BuiltinTool.LIST_ACTIVE_TIMERS -> "还有几个计时器|查看倒计时"
    BuiltinTool.READ_SMS_CODE -> "短信验证码|最新验证码"
    BuiltinTool.GET_SETTING -> "读取系统设置|查询设置项"
    BuiltinTool.RECENT_APP_ACTIVITY -> "最近打开过|最近用过|最近应用"
    BuiltinTool.APP_USAGE_SUMMARY -> "使用时长|用了多久|屏幕使用时间"
    BuiltinTool.GET_CURRENT_LOCATION -> "我在哪|我的位置|当前位置"
    BuiltinTool.GET_DEVICE_ENVIRONMENT -> "设备环境|环境信息"
    BuiltinTool.GET_HEALTH_SUMMARY -> "健康数据|今天走了多少步"
    BuiltinTool.GET_LOGCAT -> "系统日志|查看日志"
    BuiltinTool.SET_SOUND_MODE -> "静音模式|振动模式|响铃模式"
    BuiltinTool.SET_DO_NOT_DISTURB -> "免打扰|勿扰模式"
    BuiltinTool.SET_HOTSPOT -> "打开热点|关闭热点"
    BuiltinTool.SET_SETTING -> "修改系统设置|写入设置项"
    BuiltinTool.SET_DEVICE_STATE -> "打开蓝牙|关闭蓝牙|打开无线网络"
    BuiltinTool.APP_STATE_CONTROL -> "冻结应用|解冻应用|强行停止"
    BuiltinTool.WEB_SEARCH -> "网上搜|上网查|联网搜索"
    BuiltinTool.FETCH_URL -> "读取网页|提取网页内容"
    BuiltinTool.BROWSER_USE -> "浏览网页|打开网页"
    BuiltinTool.GENERATE_IMAGE -> "生成图片|画一张|生成一张"
    BuiltinTool.READ_IMAGE -> "查看图片|识别图片"
    BuiltinTool.READ_FILE -> "读取文件|文件内容"
    BuiltinTool.WRITE_FILE -> "写入文件|新建文件"
    BuiltinTool.EDIT_FILE -> "修改文件|编辑文件"
    BuiltinTool.STAT_FILE -> "文件大小|文件属性"
    BuiltinTool.LIST_DIRECTORY -> "列出目录|目录下有哪些"
    BuiltinTool.GLOB_FILES -> "按文件名查找|搜索文件"
    BuiltinTool.GREP_FILES -> "搜索文件内容|文件里搜索"
    BuiltinTool.GET_CURRENT_CONTEXT -> "现在几点|今天几号|当前时间"
    BuiltinTool.SEARCH_APPS -> "已安装的应用|安装了哪些应用|搜索软件|查找应用|应用包名|installed apps|search apps"
    BuiltinTool.LAUNCH_APP -> "打开应用|启动应用|打开软件|启动软件|启动微信"
    BuiltinTool.PRESENT_TO_USER -> "显示到主屏|切到前台"
    BuiltinTool.OPEN_URI -> "打开链接|打开网址"
    BuiltinTool.MEMORY_GET -> "查一下长期记忆|查询记忆|还记得|我的偏好"
    BuiltinTool.MEMORY_WRITE -> "帮我记住|请记住|保存到长期记忆"
    BuiltinTool.MIND_READ -> "查看跟进|查看提醒偏好|查探索笔记"
    BuiltinTool.MIND_UPDATE -> "更新跟进|添加跟进|修改提醒偏好"
    BuiltinTool.MIND_WRITE_BRIEF -> "写探索笔记|保存研究笔记"
    BuiltinTool.MIND_FORGET -> "忘掉|忘记这条|删除记忆"
    BuiltinTool.SKILLS_LIST -> "有哪些技能|已安装的技能"
    BuiltinTool.SKILLS_READ -> "查看技能说明|查看技能"
    BuiltinTool.SKILLS_READ_RESOURCE -> "查看技能资源|技能文件"
    BuiltinTool.SKILLS_LIST_CURATED -> "推荐技能|技能市场"
    BuiltinTool.SKILLS_INSPECT_GITHUB -> "检查技能仓库|检查远程技能"
    BuiltinTool.SKILLS_INSTALL_FROM_GITHUB -> "安装技能|从github安装"
    BuiltinTool.MANAGE_AUTOMATION -> "管理规则|管理录制|管理宏|更新规则|修改录制|修复规则|编辑规则|编辑录制|快照|签到规则"
    BuiltinTool.SCHEDULED_TASKS -> "定时任务|每天提醒|定时执行"
    BuiltinTool.SUBAGENT -> "派个助手|分派子任务"
    BuiltinTool.RECENT_NOTIFICATIONS -> "通知栏有|当前通知|查看通知|读通知|收到哪些通知|有哪些通知|通知数量|active notifications"
    BuiltinTool.SEARCH_NOTIFICATION_HISTORY -> "历史通知|过去的通知|以前的通知|通知记录|昨天的通知|notification history"
}

/** 标题与别名只拆分一次。 */
private val terms = BuiltinTool.entries.associateWith { (it.phrases().split('|') + it.title).sortedByDescending(String::length) }

/** 跨越应用名和数量词的常见表达。 */
private val patterns = mapOf(
    BuiltinTool.SEARCH_APPS to Regex("(搜|查|找|安装).{0,20}(包名|装了没|安装了没|安装的.{0,8}应用)|有没有安装|装了哪些|有没有装|手机上.{0,10}装了没"),
    BuiltinTool.RECENT_NOTIFICATIONS to Regex("(通知栏|通知中心).{0,10}(几条|多少|什么)|几条通知"),
    BuiltinTool.SET_ALARM to Regex("(设置|设个|定个|添加|定一个).{0,14}闹钟"),
    BuiltinTool.LIST_ALARMS to Regex("(看看|查|列出).{0,12}闹钟|闹钟.{0,6}(几个|哪些)"),
    BuiltinTool.GET_DISPLAY_STATE to Regex("亮度.{0,6}(多少|几档|多高)"),
    BuiltinTool.GET_SOUND_STATE to Regex("音量.{0,6}(多少|几档|多大)"),
    BuiltinTool.GET_FLASHLIGHT to Regex("手电筒.{0,6}(开着|状态|开没开)"),
    BuiltinTool.SET_FLASHLIGHT to Regex("手电筒.{0,4}(打开|关掉|关闭)"),
    BuiltinTool.SET_BRIGHTNESS to Regex("亮度.{0,6}(调|改|设)"),
    BuiltinTool.SET_VOLUME to Regex("音量.{0,6}(调|改|设)"),
    BuiltinTool.LAUNCH_APP to Regex("^(请)?(帮我)?(打开|启动).{1,18}$"),
)

/**
 * 排除重叠短词，优先匹配更具体的动作。
 * @param text 用户请求或模型查询
 * @return 最多三个候选标识
 */
internal fun discoveryHints(text: String): List<String> {
    val query = text.trim().take(512)
    if (query.isEmpty()) return emptyList()
    val matches = terms.mapNotNull { (tool, words) ->
        val hit = words.firstOrNull { query.contains(it, ignoreCase = true) }
        val pattern = patterns[tool]?.containsMatchIn(query) == true
        val score = when {
            query == tool.title || query.equals(tool.id, true) -> 100
            pattern && tool != BuiltinTool.LAUNCH_APP -> 80
            hit != null -> hit.length
            pattern -> 1
            else -> return@mapNotNull null
        }
        tool to score
    }.sortedByDescending { it.second }
    val best = matches.firstOrNull()?.second ?: return emptyList()
    return matches.filter { it.second == best }.take(3).map { it.first.id }
}

/** 说明、否定和复合请求不触发自动弹卡。 */
private val nonCommand = Regex("不要|不用|别|取消|暂不|不需要|不允许|不准|停止执行|暂时不|不想|不能|禁止|无需|如何|怎么|为什么|能否|能不能|可不可以|教程|举例|是否|支持吗|是什么|告诉我如何|教我|解释|并且|然后|再帮|并发|如果|假如|[？?]")

/** 仅对执行式表达提前询问，普通聊天仍由模型理解。 */
private val requestStart = Regex("^(请|明早|明天|每天|现在|帮我|给我|查|看|搜|找|读|写|设|调|开|关|点|长按|滑|滚|输入|复制|定|提醒|我想|把|列出|生成|画|删除|修改|添加|记住|忘掉|播放|暂停|启动|运行|执行|叫醒|手电筒|闹钟|音量|亮度)")

/**
 * 明确的执行语句才进入本地预检，未匹配时保留模型按需查询。
 * @param text 用户原话
 * @return 唯一候选动作
 */
internal fun requestedAction(text: String): String? {
    val command = text.trim().trimEnd('。', '！', '!')
    if (command.length !in 2..100) return null
    val first = command.substringBefore('，').substringBefore(',')
    if (nonCommand.containsMatchIn(first) || command.contains("然后") || command.contains("并发")) return null
    if (!requestStart.containsMatchIn(first)) return null
    val id = discoveryHints(first).singleOrNull() ?: return null
    // 网址、文件路径与复合请求由模型消歧，未知应用名称允许走启动工具。
    if (id == BuiltinTool.LAUNCH_APP.id && (first.contains('/') || first.contains("文件") ||
            first.contains("并") || first.contains("功能") || first.contains("权限"))
    ) return null
    return id
}
