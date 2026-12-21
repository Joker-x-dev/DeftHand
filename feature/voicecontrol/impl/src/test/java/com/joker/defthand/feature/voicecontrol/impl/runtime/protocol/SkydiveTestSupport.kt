/**
 * Skydive 协议单测共享辅助
 *
 * 提供虚拟时间调度器、顺序标识生成与 JSON 事件构造工具。
 *
 * @author Joker.X
 */
package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import org.json.JSONObject

/**
 * 基于测试调度器创建虚拟时间协议调度器。
 *
 * @return 使用测试虚拟时间计时与触发任务的调度器
 */
internal fun TestScope.skydiveScheduler(): SkydiveScheduler = object : SkydiveScheduler {
    /** 返回测试虚拟时间当前毫秒数。 */
    override fun now(): Long = testScheduler.currentTime

    /** 在测试作用域内延迟执行任务，取消时终止协程。 */
    override fun schedule(delayMs: Long, task: () -> Unit): SkydiveCancellable {
        val job = launch {
            delay(delayMs)
            task()
        }
        return SkydiveCancellable { job.cancel() }
    }
}

/**
 * 创建按前缀递增的确定性标识生成器。
 *
 * @param prefix 标识前缀
 * @return 每次调用返回新标识的函数
 */
internal fun sequentialUuid(prefix: String = "id"): () -> String {
    var count = 0
    return { "${prefix}${++count}" }
}

/**
 * 按指定键值构造 JSON 对象。
 *
 * @param pairs 键与值交替排列的参数
 * @return 构造完成的 JSON 对象
 */
internal fun jsonOf(vararg pairs: Pair<String, Any?>): JSONObject {
    val result = JSONObject()
    for ((key, value) in pairs) result.putRaw(key, value)
    return result
}

/**
 * 将覆盖字段应用到已有事件对象，值为 JsUndefined 时移除对应键。
 *
 * @param overrides 待覆盖字段
 * @return 合并后的事件对象
 */
internal fun withOverrides(base: JSONObject, overrides: JSONObject): JSONObject {
    for (key in overrides.keys()) {
        val value = overrides.raw(key)
        if (value === JsUndefined) base.remove(key) else base.putRaw(key, value)
    }
    return base
}
