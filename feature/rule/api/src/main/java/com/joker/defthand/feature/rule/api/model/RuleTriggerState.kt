package com.joker.defthand.feature.rule.api.model

import android.content.ComponentName
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 规则触发的进程级共享状态。
 *
 * 规则状态机需要跨规则读取「最近一次触发」与「应用切换时刻」，这些值由引擎写入、
 * 由规则对象读取，因此以顶层可变量承载。
 *
 * @author Joker.X
 */

/** 最近触发的规则。 */
@Volatile
var lastTriggerRule: ResolvedRule? = null

/** 最近一次触发时间。 */
@Volatile
var lastTriggerTime = 0L

/** 最近一次顶层应用切换时间。 */
@Volatile
var appChangeTime = 0L

/** 输入法包名，用于过滤输入法事件。 */
var imeAppId = ""

/** 桌面包名，用于判断是否匹配桌面。 */
var launcherAppId = ""

/** 桌面包名数据流，桌面切换时驱动规则汇总重算。 */
val launcherAppIdFlow: MutableStateFlow<String> = MutableStateFlow("")

/** 系统近期任务界面组件名。 */
var systemRecentCn = ComponentName("", "")

/** 系统界面包名。 */
const val SYSTEM_UI_APP_ID = "com.android.systemui"
