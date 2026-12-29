package com.joker.defthand.feature.demo.api.navigation

import com.joker.defthand.core.navigation.AppPageTransition
import com.joker.defthand.core.navigation.navigate

/**
 * Demo 模块导航封装
 *
 * 统一管理 Demo 模块页面跳转，避免在多个 ViewModel 中
 * 编写重复的中转方法。
 *
 * @author Joker.X
 */
object DemoNavigator {

    /**
     * 打开悬浮窗场景。
     * @param scene 场景类型
     */
    fun toWindowSample(scene: DemoRoutes.WindowScene) {
        navigate(DemoRoutes.WindowSample(scene))
    }

    /** 打开悬浮窗交互示例。 */
    fun toFloating() {
        navigate(DemoRoutes.Floating)
    }

    /**
     * 打开动画预设列表或指定预设的详情。
     * @param transition 选中的转场
     * @param origin 触发转场的入口
     */
    fun toMotion(
        transition: AppPageTransition? = null,
        origin: DemoRoutes.MotionOrigin = DemoRoutes.MotionOrigin.Preset,
    ) {
        navigate(DemoRoutes.Motion(transition, origin))
    }


    /**
     * 跳转到网络状态示例页
     *
     * @author Joker.X
     */
    fun toNetworkDemo() {
        navigate(DemoRoutes.NetworkDemo)
    }

    /**
     * 跳转到网络列表示例页
     *
     * @author Joker.X
     */
    fun toNetworkListDemo() {
        navigate(DemoRoutes.NetworkListDemo)
    }

    /**
     * 跳转到数据库示例页
     *
     * @author Joker.X
     */
    fun toDatabase() {
        navigate(DemoRoutes.Database)
    }

    /**
     * 跳转到本地存储示例页
     *
     * @author Joker.X
     */
    fun toLocalStorage() {
        navigate(DemoRoutes.LocalStorage)
    }

    /**
     * 跳转到状态管理示例页
     *
     * @author Joker.X
     */
    fun toStateManagement() {
        navigate(DemoRoutes.StateManagement)
    }

    /**
     * 跳转到网络请求示例页
     *
     * @author Joker.X
     */
    fun toNetworkRequest() {
        navigate(DemoRoutes.NetworkRequest)
    }

    /**
     * 跳转到带参示例页
     *
     * @param goodsId 商品 ID
     * @author Joker.X
     */
    fun toNavigationWithArgs(goodsId: Long = 0) {
        navigate(DemoRoutes.NavigationWithArgs(goodsId = goodsId))
    }

    /**
     * 跳转到结果回传示例页
     *
     * @author Joker.X
     */
    fun toNavigationResult() {
        navigate(DemoRoutes.NavigationResult)
    }

    /**
     * 跳转到屏幕适配示例页
     *
     * @author Joker.X
     */
    fun toScreenAdaptDemo() {
        navigate(DemoRoutes.ScreenAdaptDemo)
    }

    /**
     * 跳转到全局 Snackbar 示例页
     *
     * @author Joker.X
     */
    fun toSnackbarDemo() {
        navigate(DemoRoutes.SnackbarDemo)
    }

    /**
     * 跳转到全局 Dialog 示例页
     *
     * @author Joker.X
     */
    fun toDialogDemo() {
        navigate(DemoRoutes.DialogDemo)
    }

    /**
     * 跳转到输入区形态示例页
     *
     * @author Joker.X
     */
    fun toComposerStates() {
        navigate(DemoRoutes.ComposerStates)
    }

    /** 打开列表项规范示例页。 */
    fun toListGuide() {
        navigate(DemoRoutes.ListGuide)
    }

    /** 打开表单规范示例页。 */
    fun toFormGuide() {
        navigate(DemoRoutes.FormGuide)
    }
}
