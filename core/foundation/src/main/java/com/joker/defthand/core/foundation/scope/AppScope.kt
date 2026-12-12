package com.joker.defthand.core.foundation.scope

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 应用进程级协程作用域。
 *
 * 订阅汇总、应用列表刷新与触发记录写入等任务需要在应用进程存活期间持续运行且与界面无关，
 * 因此使用默认调度器；无障碍服务等界面相关操作使用服务自身的协程作用域。
 *
 * @author Joker.X
 */
val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
