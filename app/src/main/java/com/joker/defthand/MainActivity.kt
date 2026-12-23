package com.joker.defthand

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.captionBarPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.joker.defthand.core.sdk.analytics.UmengAnalytics
import com.joker.defthand.core.sdk.auth.QqAuthClient
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.resolveDarkTheme
import com.joker.defthand.navigation.AppNavHost
import com.joker.defthand.navigation.ScheduledTaskDeepLink
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.main.api.navigation.MainRoutes
import com.joker.defthand.bootstrap.ResumeServiceSync
import com.joker.defthand.core.navigation.AppNavigator
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.core.state.AppSnackbarInsets
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.data.update.AppUpdateManager
import com.joker.defthand.core.ui.component.dialog.AppDialogHost
import com.joker.defthand.core.ui.component.scaffold.ProvidePageMaterial
import com.joker.defthand.core.ui.component.sheet.AppBottomSheetHost
import com.joker.defthand.core.ui.component.fps.FpsMonitor
import com.joker.defthand.core.ui.component.snackbar.AppSnackbarHost
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHost
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.squircle.LocalSquircleEnabled
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.ThemeColorSpec
import io.github.suqi8.coui.kmp.theme.ThemePaletteStyle

/**
 * 应用的主Activity
 * 使用@AndroidEntryPoint注解标记为Hilt依赖注入的入口点
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private companion object {
        /** 启动页动图总时长：38 帧 × 20ms，共 760ms。 */
        const val SPLASH_ANIMATION_MILLIS = 760L
    }

    @Inject
    lateinit var navigator: AppNavigator

    @Inject
    lateinit var appSettingsState: AppSettingsState

    // 三方 SDK 客户端：QQ 授权回调与友盟会话上报
    @Inject
    lateinit var qqAuthClient: QqAuthClient

    @Inject
    lateinit var umengAnalytics: UmengAnalytics

    /** 主界面 ViewModel，承载启动阶段的更新检查。 */
    private val viewModel: MainActivityViewModel by viewModels()

    /** 启动页动图是否仍在播放，播放结束前保持系统启动页可见。 */
    private var splashAnimationRunning = true

    /** 本 Activity 注册的归档会话入口，用于销毁时按引用身份清理。 */
    private var archivedConversationOpener: ((String) -> Unit)? = null

    /**
     * 创建 Activity 界面并挂载应用主题、全局反馈宿主与导航宿主。
     *
     * @param savedInstanceState Activity 重建时保存的实例状态
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        // 启动页
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        // 启用边缘到边缘的显示效果
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // 设置Compose内容
        setContent {
            val settings by appSettingsState.uiState.collectAsState()
            val colorSchemeMode = when (settings.themeMode) {
                1 -> ColorSchemeMode.Light
                2 -> ColorSchemeMode.Dark
                3 -> ColorSchemeMode.MonetSystem
                4 -> ColorSchemeMode.MonetLight
                5 -> ColorSchemeMode.MonetDark
                else -> ColorSchemeMode.System
            }
            // 解析应用实际明暗状态，系统栏图标颜色与主题切换保持同步。
            val darkMode = resolveDarkTheme(colorSchemeMode, isSystemInDarkTheme())
            DisposableEffect(darkMode) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { darkMode },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { darkMode },
                )
                // 关闭导航栏对比度保护层，避免部分机型叠加半透明遮罩。
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                onDispose {}
            }
            val keyColors: List<Color?> = listOf(
                null,
                Color(0xFF6750A4),
                Color(0xFF006A6A),
                Color(0xFF9A4520),
            )
            AppTheme(
                colorSchemeMode = colorSchemeMode,
                keyColor = keyColors.getOrNull(settings.keyColor),
                colorSpec = ThemeColorSpec.entries.getOrElse(settings.colorSpec) { ThemeColorSpec.Spec2021 },
                paletteStyle = ThemePaletteStyle.entries.getOrElse(settings.paletteStyle) { ThemePaletteStyle.TonalSpot },
            ) {
                CompositionLocalProvider(
                    LocalAppSettings provides settings,
                    LocalSquircleEnabled provides settings.enableSquircle,
                ) {
                    // 首帧组合完成后再检查更新，避免启动期窗口状态尚未稳定时弹出提示。
                    LaunchedEffect(Unit) {
                        viewModel.checkUpdateOnLaunch()
                    }
                    // 根级内容录制层：只录制导航宿主，弹层由同一窗口的根 Scaffold 绘制在其上层，
                    // 采样方与被采样内容互不包含，材质模糊才能在下方内容上生效。
                    val surfaceColor = COUITheme.colorScheme.backgroundWithCard
                    // 不透明底色由 record 参数在捕获层内补齐，屏幕与捕获共用一次内容录制。
                    val rootBackdrop: LayerBackdrop? = if (isRuntimeShaderSupported()) {
                        rememberLayerBackdrop(backgroundColor = surfaceColor)
                    } else {
                        null
                    }
                    // 根 Scaffold 承载全局弹层宿主：对话框与底部面板因此渲染在录制层之外，
                    // 覆盖整个窗口且不被页面容器裁剪。
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = surfaceColor,
                        // 页面自行处理系统栏 Insets，根骨架不重复消费。
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    ) { _ ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (rootBackdrop != null) {
                                            Modifier.layerBackdrop(rootBackdrop)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                // 设置应用的导航宿主，并传入导航管理器和路由注册器
                                AppNavHost(navigator = navigator)
                            }
                            // 弹层宿主读取根录制层，面板背景据此绘制材质模糊。
                            ProvidePageMaterial(rootBackdrop) {
                                // 全局 Snackbar 宿主，覆盖在所有页面之上，并避让主页面底部导航栏
                                AppSnackbarHost(bottomPadding = AppSnackbarInsets.bottomBarHeight)
                                // 全局对话框宿主，覆盖在所有页面之上
                                AppDialogHost()
                                // 全局底部弹出层宿主，覆盖在所有页面之上
                                AppBottomSheetHost()
                                if (settings.showFpsMonitor) {
                                    FpsMonitor(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                            .captionBarPadding(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 归档会话入口由主界面接管：切换当前会话并回到主聊天界面
        // 仅捕获应用级导航管理器，避免静态回调持有 Activity 实例
        val appNavigator = navigator
        val opener: (String) -> Unit = { key ->
            AiConversationState.selectConversation(key)
            appNavigator.navigateBackTo(MainRoutes.Main)
        }
        archivedConversationOpener = opener
        AiNavigator.archivedConversationOpener = opener
        // 通知点击进入时按动作打开归档会话或任务详情
        handleScheduledIntent(intent)

        // 启动页停留时长与动图总时长对齐，动画播完立即进入应用
        splashScreen.setKeepOnScreenCondition {
            splashAnimationRunning
        }
        lifecycleScope.launch {
            delay(SPLASH_ANIMATION_MILLIS)
            splashAnimationRunning = false
        }

    }

    /**
     * 处理通知携带的页面跳转。
     *
     * 冷启动时导航命令进入队列，由导航宿主挂载后执行；运行中直接生效。
     *
     * @param intent 启动或新到达的意图
     */
    private fun handleScheduledIntent(intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            ScheduledTaskDeepLink.ACTION_OPEN_RUN -> {
                val conversationKey = intent.getStringExtra(ScheduledTaskDeepLink.EXTRA_CONVERSATION_KEY)
                if (conversationKey.isNullOrBlank()) {
                    handleOpenTask(intent)
                } else {
                    AiConversationState.selectConversation(conversationKey)
                    navigator.navigateBackTo(MainRoutes.Main)
                }
            }
            ScheduledTaskDeepLink.ACTION_OPEN_TASK -> handleOpenTask(intent)
            else -> Unit
        }
        intent.action = null
        intent.removeExtra(ScheduledTaskDeepLink.EXTRA_TASK_ID)
        intent.removeExtra(ScheduledTaskDeepLink.EXTRA_CONVERSATION_KEY)
    }

    /** 打开定时任务详情页，缺少任务标识时忽略。 */
    private fun handleOpenTask(intent: Intent) {
        val taskId = intent.getStringExtra(ScheduledTaskDeepLink.EXTRA_TASK_ID)
        if (!taskId.isNullOrBlank()) navigator.navigateTo(AiRoutes.ScheduledTaskDetail(taskId))
    }

    /**
     * 接收运行中通知点击的新意图并导航到对应任务或归档会话。
     *
     * @param intent 新到达的意图
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleScheduledIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // 页面恢复时上报友盟会话统计
        umengAnalytics.onResume(this)
        // 前台服务不允许在后台启动，回到前台时按当前设置补一次同步
        ResumeServiceSync.sync()
        // 已开启的本地 MCP 服务在进程重建或返回前台时恢复监听
        lifecycleScope.launch(Dispatchers.IO) {
            McpServerHost.applySettings(applicationContext)
        }
    }

    /**
     * 页面暂停时上报友盟会话统计
     */
    override fun onPause() {
        super.onPause()
        umengAnalytics.onPause(this)
    }

    /**
     * 销毁时清理本 Activity 注册的归档会话入口，避免静态字段保留失效回调。
     */
    override fun onDestroy() {
        // 仅清理本 Activity 注册的入口，避免影响新创建 Activity 的注册结果
        if (AiNavigator.archivedConversationOpener === archivedConversationOpener) {
            AiNavigator.archivedConversationOpener = null
        }
        archivedConversationOpener = null
        super.onDestroy()
    }

    /**
     * 转发 QQ 授权回调给 QQ SDK
     *
     * @param requestCode 请求码
     * @param resultCode 结果码
     * @param data 授权返回数据
     * @author Joker.X
     */
    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        // 由 SDK 客户端判断是否属于 QQ 授权回调，业务侧不感知具体请求码
        qqAuthClient.handleActivityResult(requestCode, resultCode, data)
        super.onActivityResult(requestCode, resultCode, data)
    }
}
