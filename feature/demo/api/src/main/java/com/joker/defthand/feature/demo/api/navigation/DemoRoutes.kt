package com.joker.defthand.feature.demo.api.navigation

import androidx.navigation3.runtime.NavKey
import com.joker.defthand.core.navigation.AppPageTransition
import kotlinx.serialization.Serializable

/**
 * Demo 模块路由
 *
 * @author Joker.X
 */
object DemoRoutes {

    /** 悬浮窗交互示例。 */
    @Serializable
    data object Floating : NavKey

    /**
     * 悬浮窗场景入口。
     * @param scene 需要演示的交互
     */
    @Serializable
    data class WindowSample(val scene: WindowScene) : NavKey

    /** 可独立进入的悬浮窗示例。 */
    @Serializable
    enum class WindowScene {
        /** 基本动效。 */
        Motion,
        /** 快照采集。 */
        Snapshot,
        /** 界面信息。 */
        Activity,
        /** 事件流。 */
        Events,
        /** 宏列表。 */
        Macros,
        /** 宏配置。 */
        Detail,
        /** 录制控制。 */
        Recording,
        /** 快捷回放。 */
        Shortcut,
        /** AI悬浮球。 */
        Ball,
        /** 语音交互。 */
        Voice,
        /** 对话卡片。 */
        Chat,
        /** 任务控制。 */
        Task,
        /** 操作确认。 */
        Confirm,
        /** 画中画。 */
        Pip,
    }

    /** 转场入口类型，用于区分同一预设的不同来源。 */
    @Serializable
    enum class MotionOrigin {
        /** 默认预设。 */
        Preset,
        /** 分组列表行。 */
        ListItem,
        /** 网格卡片。 */
        Grid,
    }

    /**
     * 导航动画示例。
     * @param origin 触发转场的入口
     * @param transition 详情转场，空值表示预设列表
     */
    @Serializable
    data class Motion(
        val transition: AppPageTransition? = null,
        val origin: MotionOrigin = MotionOrigin.Preset,
    ) : NavKey


    /**
     * 小窗调试页路由
     *
     * 用于验证虚拟屏、跨屏启动与定向注入在真机上的可用性。
     *
     * @author Joker.X
     */
    @Serializable
    data object SmallWindow : NavKey
    /**
     * Network Demo 示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object NetworkDemo : NavKey

    /**
     * Network List Demo 示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object NetworkListDemo : NavKey

    /**
     * 数据库示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object Database : NavKey

    /**
     * 本地存储示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object LocalStorage : NavKey

    /**
     * 状态管理示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object StateManagement : NavKey

    /**
     * 通用网络请求示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object NetworkRequest : NavKey

    /**
     * 带参跳转示例页路由
     *
     * @param goodsId 商品 ID
     * @author Joker.X
     */
    @Serializable
    data class NavigationWithArgs(
        val goodsId: Long,
    ) : NavKey

    /**
     * 结果回传示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object NavigationResult : NavKey

    /**
     * 屏幕适配示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object ScreenAdaptDemo : NavKey

    /**
     * 全局 Snackbar 示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object SnackbarDemo : NavKey

    /**
     * 全局 Dialog 示例页路由
     *
     * @author Joker.X
     */
    @Serializable
    data object DialogDemo : NavKey

    /**
     * 输入区形态示例页路由
     *
     * 静态陈列 AI 输入区全部形态，供真机逐形态对照调参。
     *
     * @author Joker.X
     */
    @Serializable
    data object ComposerStates : NavKey

    /** 列表项规范示例页 */
    @Serializable
    data object ListGuide : NavKey

    /** 表单规范示例页 */
    @Serializable
    data object FormGuide : NavKey
}
