package com.joker.defthand.feature.rule.api.model

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.automation.privilege.boundsInScreen
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import com.joker.defthand.feature.rule.api.service.RuleGestureHost

/**
 * 外部调用使用的动作描述。
 *
 * 供后续的快照审查与外部控制入口按选择器直接执行一次动作，与订阅规则共用同一套执行器。
 *
 * @param selector 目标选择器
 * @param fastQuery 是否使用快速查询
 * @param action 动作名称，为空时按位置或滑动参数推断
 * @param position 点击位置表达式
 * @param swipeArg 滑动参数
 * @author Joker.X
 */
@Serializable
data class GkdAction(
    val selector: String,
    val fastQuery: Boolean = false,
    val action: String? = null,
    override val position: RawSubscription.Position? = null,
    override val swipeArg: RawSubscription.SwipeArg? = null,
) : RawSubscription.LocationProps

/**
 * 动作执行结果。
 *
 * @param action 动作名称
 * @param result 是否执行成功
 * @param shell 是否经由特权服务执行
 * @param position 实际执行的坐标
 * @author Joker.X
 */
@Serializable
data class ActionResult(
    val action: String,
    val result: Boolean,
    val shell: Boolean = false,
    val position: Pair<Float, Float>? = null,
)

/**
 * 动作执行器。
 *
 * 每种动作都优先使用节点级 API，失败或不可用时回退到坐标手势；坐标手势再优先交由
 * 特权服务的输入注入，不可用时回退到无障碍手势派发。
 *
 * @param action 动作名称
 * @author Joker.X
 */
sealed class ActionPerformer(val action: String) {

    /**
     * 在目标节点上执行动作。
     *
     * @param node 目标节点
     * @param locationProps 位置与滑动参数
     * @return 动作执行结果
     * @author Joker.X
     */
    abstract suspend fun perform(
        node: AccessibilityNodeInfo,
        locationProps: RawSubscription.LocationProps,
    ): ActionResult

    /** 点击节点自身。 */
    data object ClickNode : ActionPerformer("clickNode") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult {
            val result = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (result) RuleGestureHost.addNodePosition?.invoke(node)
            return ActionResult(action = action, result = result)
        }
    }

    /** 点击节点中心或指定位置。 */
    data object ClickCenter : ActionPerformer("clickCenter") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult {
            val rect = node.boundsInScreen
            val point = locationProps.position?.calc(rect)
            val x = point?.first ?: ((rect.right + rect.left) / 2f)
            val y = point?.second ?: ((rect.bottom + rect.top) / 2f)
            if (!ScreenMetrics.inScreen(x, y)) {
                return ActionResult(action = action, result = false, position = x to y)
            }
            val result = if (privilegeContextFlow.value?.tap(x, y) == true) {
                true
            } else {
                dispatchTap(x, y, ViewConfiguration.getTapTimeout().toLong())
            }
            if (result) RuleGestureHost.addXyPosition?.invoke(x, y)
            return ActionResult(action = action, result = result, position = x to y)
        }
    }

    /** 点击节点，可点击时优先使用节点动作。 */
    data object Click : ActionPerformer("click") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult {
            if (node.isClickable) {
                val result = ClickNode.perform(node, locationProps)
                if (result.result) return result
            }
            return ClickCenter.perform(node, locationProps)
        }
    }

    /** 长按节点自身。 */
    data object LongClickNode : ActionPerformer("longClickNode") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult {
            val result = node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
            if (result) {
                RuleGestureHost.addNodePosition?.invoke(node)
                delay(LONG_DURATION.milliseconds)
            }
            return ActionResult(action = action, result = result)
        }
    }

    /** 长按节点中心或指定位置。 */
    data object LongClickCenter : ActionPerformer("longClickCenter") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult {
            val rect = node.boundsInScreen
            val point = locationProps.position?.calc(rect)
            val x = point?.first ?: ((rect.right + rect.left) / 2f)
            val y = point?.second ?: ((rect.bottom + rect.top) / 2f)
            if (!ScreenMetrics.inScreen(x, y)) {
                return ActionResult(action = action, result = false, position = x to y)
            }
            val result = if (privilegeContextFlow.value?.tap(x, y, LONG_DURATION) == true) {
                true
            } else {
                dispatchTap(x, y, LONG_DURATION).also {
                    if (it) delay(LONG_DURATION.milliseconds)
                }
            }
            if (result) RuleGestureHost.addXyPosition?.invoke(x, y)
            return ActionResult(action = action, result = result, position = x to y)
        }
    }

    /** 长按节点，可长按时优先使用节点动作。 */
    data object LongClick : ActionPerformer("longClick") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult {
            if (node.isLongClickable) {
                val result = LongClickNode.perform(node, locationProps)
                if (result.result) return result
            }
            return LongClickCenter.perform(node, locationProps)
        }
    }

    /** 执行返回。 */
    data object Back : ActionPerformer("back") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult = ActionResult(action = action, result = A11yRuntime.performActionBack())
    }

    /** 不执行任何动作，仅用于记录命中。 */
    data object None : ActionPerformer("none") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult = ActionResult(action = action, result = true)
    }

    /** 在节点范围内滑动。 */
    data object Swipe : ActionPerformer("swipe") {
        override suspend fun perform(
            node: AccessibilityNodeInfo,
            locationProps: RawSubscription.LocationProps,
        ): ActionResult {
            val rect = node.boundsInScreen
            val swipeArg = locationProps.swipeArg
                ?: return ActionResult(action = action, result = false)
            val start = swipeArg.start.calc(rect)
            val end = swipeArg.end?.calc(rect) ?: start
            if (start == null || end == null) {
                return ActionResult(action = action, result = false)
            }
            val (startX, startY) = start
            val (endX, endY) = end
            if (!(ScreenMetrics.inScreen(startX, startY) && ScreenMetrics.inScreen(endX, endY))) {
                return ActionResult(action = action, result = false, position = endX to endY)
            }
            if (
                privilegeContextFlow.value?.swipe(startX, startY, endX, endY, swipeArg.duration) == true
            ) {
                RuleGestureHost.addSwipePosition?.invoke(
                    startX, startY, endX, endY, swipeArg.duration,
                )
                return ActionResult(action = action, result = true, shell = true, position = endX to endY)
            }
            val result = dispatchSwipe(startX, startY, endX, endY, swipeArg.duration).also {
                if (it) delay(swipeArg.duration.milliseconds)
            }
            if (result) {
                RuleGestureHost.addSwipePosition?.invoke(
                    startX, startY, endX, endY, swipeArg.duration,
                )
            }
            return ActionResult(action = action, result = result, position = endX to endY)
        }
    }

    companion object {
        /** 长按与长按坐标手势的时长。 */
        const val LONG_DURATION = 500L

        private val allSubObjects by lazy {
            arrayOf(
                ClickNode,
                ClickCenter,
                Click,
                LongClickNode,
                LongClickCenter,
                LongClick,
                Back,
                None,
                Swipe,
            )
        }

        /**
         * 按名称查找动作执行器。
         *
         * @param action 动作名称
         * @return 动作执行器，未匹配时返回 [Click]
         * @author Joker.X
         */
        fun getAction(action: String?): ActionPerformer =
            allSubObjects.find { it.action == action } ?: Click

        /**
         * 派发点击手势。
         *
         * @param x 横坐标
         * @param y 纵坐标
         * @param duration 按压时长
         * @return 手势派发成功时为 true
         * @author Joker.X
         */
        private fun dispatchTap(x: Float, y: Float, duration: Long): Boolean {
            val gesture = GestureDescription.Builder().addStroke(
                GestureDescription.StrokeDescription(Path().apply { moveTo(x, y) }, 0, duration)
            )
            return RuleGestureHost.dispatchGesture?.invoke(gesture.build()) == true
        }

        /**
         * 派发滑动手势。
         *
         * @param startX 起点横坐标
         * @param startY 起点纵坐标
         * @param endX 终点横坐标
         * @param endY 终点纵坐标
         * @param duration 滑动时长
         * @return 手势派发成功时为 true
         * @author Joker.X
         */
        private fun dispatchSwipe(
            startX: Float,
            startY: Float,
            endX: Float,
            endY: Float,
            duration: Long,
        ): Boolean {
            val gesture = GestureDescription.Builder().addStroke(
                GestureDescription.StrokeDescription(
                    Path().apply {
                        moveTo(startX, startY)
                        lineTo(endX, endY)
                    },
                    0,
                    duration,
                )
            )
            return RuleGestureHost.dispatchGesture?.invoke(gesture.build()) == true
        }
    }
}
