package com.joker.defthand.feature.rule.impl.editor.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 编辑模式自动保存调度器。
 *
 * 编辑模式没有保存按钮：所有改动都直接落盘。文本输入按 [debounceMillis] 合并连续按键，
 * 增删、切换这类离散操作可以调用 [submitNow] 立即落盘，页面离开时调用 [flush] 冲刷尚未执行的一次提交。
 *
 * 提交使用应用级作用域而不是页面作用域：页面销毁会取消 ViewModel 作用域，
 * 沿用它在「返回上一页」的瞬间会把最后一次提交一并取消。
 *
 * @param scope 提交使用的应用级作用域
 * @param commit 提交动作，内部按当前最新草稿写盘
 * @param debounceMillis 连续输入的合并窗口
 * @author Joker.X
 */
class RuleEditorAutoSaver(
    private val scope: CoroutineScope,
    private val commit: suspend () -> Unit,
    private val debounceMillis: Long = AUTO_SAVE_DEBOUNCE_MILLIS,
) {

    /** 尚未执行的提交任务。 */
    private var pending: Job? = null

    /**
     * 安排一次去抖提交。
     *
     * 连续输入时只有最后一次会真正落盘，避免把多兆的订阅文件按按键反复读写。
     *
     * @author Joker.X
     */
    fun schedule() {
        pending?.cancel()
        pending = scope.launch {
            delay(debounceMillis)
            commit()
        }
    }

    /**
     * 立即提交。
     *
     * 用于增删、切换等离散操作：这类改动不宜延迟到输入去抖窗口之后。
     *
     * @author Joker.X
     */
    fun submitNow() {
        pending?.cancel()
        pending = scope.launch { commit() }
    }

    /**
     * 冲刷尚未执行的提交。
     *
     * 页面离开时调用。提交内部会比对内容，内容未变化时不会真正写盘，因此重复提交没有额外开销。
     *
     * @author Joker.X
     */
    fun flush() {
        pending?.cancel()
        pending = scope.launch { commit() }
    }
}

/** 连续输入合并窗口：太短会让多兆订阅被反复读写，太长会让改动延迟可见。 */
private const val AUTO_SAVE_DEBOUNCE_MILLIS = 400L
