package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 坐标参数解析器。
 *
 * 读取当前屏幕尺寸与最近一次观察的截图尺寸后完成坐标换算，把「缺少屏幕尺寸」「缺少截图尺寸」
 * 统一收敛为结构化失败，供坐标类手势工具共用。
 *
 * @param gateway 动作执行接口
 * @param observations 观察快照仓库
 * @author Joker.X
 */
internal class AgentCoordinateResolver(
    private val gateway: AgentToolActionGateway,
    private val observations: AgentToolObservationStore,
) {

    /**
     * 把工具坐标换算为屏幕像素坐标。
     *
     * @param x 水平坐标
     * @param y 垂直坐标
     * @param space 坐标空间
     * @return 换算结果
     * @author Joker.X
     */
    suspend fun resolve(
        x: Int,
        y: Int,
        space: AgentCoordinateSpace,
    ): AgentCoordinateOutcome {
        val screen = gateway.screenSize()
            ?: return AgentCoordinateOutcome.Rejected(
                code = AgentToolErrorCodes.SCREEN_GEOMETRY_UNAVAILABLE,
                message = "读不到屏幕尺寸，坐标无法换算；确认无障碍服务已连接后重试。",
            )
        val screenshot = observations.latest()?.screenshotSize
        return AgentCoordinateMapper(screen).map(x, y, space, screenshot)
    }
}
