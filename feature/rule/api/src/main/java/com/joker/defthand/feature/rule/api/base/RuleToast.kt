package com.joker.defthand.feature.rule.api.base

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.api.model.ResolvedRule
import com.joker.defthand.feature.rule.api.state.RuleSettingsState

/**
 * 规则运行提示。
 *
 * 触发提示在无障碍服务的线程中产生，需要切回主线程展示。
 *
 * @author Joker.X
 */
object RuleToast {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastToastTime = 0L

    /**
     * 展示规则触发提示。
     *
     * 高频触发时限制提示频率，避免连续弹出。
     *
     * @param rule 触发的规则
     * @author Joker.X
     */
    fun showActionToast(rule: ResolvedRule) {
        val now = System.currentTimeMillis()
        if (now - lastToastTime < 300) return
        lastToastTime = now
        val template = RuleSettingsState.storeFlow.value.actionToastText
        val text = template
            .replace("\${1}", rule.g.group.name)
            .replace("\${2}", rule.rule.name ?: rule.key?.toString().orEmpty())
            .replace("\${3}", rule.triggerCount.toString())
        show(text.ifBlank { rule.g.group.name })
    }

    /**
     * 展示一条短提示。
     *
     * @param text 提示文本
     * @author Joker.X
     */
    fun show(text: String) {
        mainHandler.post {
            runCatching {
                Toast.makeText(AppRuntimeContext.application, text, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
