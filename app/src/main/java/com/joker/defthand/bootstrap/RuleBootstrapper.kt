package com.joker.defthand.bootstrap

import android.app.Application
import com.joker.defthand.feature.rule.impl.service.RuleGestureHostBinder
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.automation.privilege.PrivilegeOwnerLifecycle
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.data.repository.A11yStoreRepository
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.automation.privilege.PrivilegeStoreRepository
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.feature.rule.api.repository.RuleSettingsRepository
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.impl.RuleSnapshotCapture
import com.joker.defthand.feature.rule.api.repository.RuleLogRecorderImpl
import com.joker.defthand.feature.rule.api.database.RuleSubsConfigStore
import com.joker.defthand.core.accessibility.AppVisibilityTracker
import com.joker.defthand.feature.rule.api.repository.RuleLogRecorderRegistry
import com.joker.defthand.feature.rule.impl.runtime.engine.initA11yFeat
import com.joker.defthand.feature.rule.impl.runtime.privilege.initRulePrivilege
import com.joker.defthand.feature.rule.impl.service.RuleA11yServiceSynchronizer
import com.joker.defthand.feature.rule.impl.service.RuleServiceController
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.state.RuleSubscriptionState
import javax.inject.Inject
import com.joker.defthand.feature.rule.impl.view.RuleRoute
import com.joker.defthand.feature.main.api.workspace.WorkspaceContent

/**
 * 规则运行时引导器。
 *
 * 规则引擎以进程级单例承载实时状态，启动时完成设置水合、无障碍与特权通道、
 * 订阅索引、应用列表与屏幕状态监听的初始化。
 *
 * @param ruleSettingsRepository 规则设置仓库
 * @param ruleSubsConfigStore 订阅配置聚合数据源
 * @param ruleLogRecorder 规则记录写入器
 * @param ruleSnapshotRepository 快照仓库
 * @param privilegeStoreRepository 高级权限偏好仓库
 * @param a11yStoreRepository 无障碍用户意图仓库
 * @param subscriptionRepository 订阅仓库
 * @author Joker.X
 */
internal class RuleBootstrapper @Inject constructor(
    private val ruleSettingsRepository: RuleSettingsRepository,
    private val ruleSubsConfigStore: RuleSubsConfigStore,
    private val ruleLogRecorder: RuleLogRecorderImpl,
    private val ruleSnapshotRepository: RuleSnapshotRepository,
    private val privilegeStoreRepository: PrivilegeStoreRepository,
    private val a11yStoreRepository: A11yStoreRepository,
    private val subscriptionRepository: SubscriptionRepository,
) : AppBootstrapper {

    /**
     * 执行规则运行时初始化。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    override fun boot(application: Application) {
        WorkspaceContent.rule = { topInset ->
            RuleRoute(topInset = topInset)
        }
        // 状态层先绑定仓库，后续组件读取设置前保证持久化入口可用
        RuleSettingsState.bind(ruleSettingsRepository)
        RuleSettingsState.initialize()
        RuleGestureHostBinder.bind()
        // 无障碍与特权意图同样要先绑定仓库，授权恢复判定才能读到用户上次的选择
        A11yServiceController.bind(a11yStoreRepository)
        PrivilegeState.bind(privilegeStoreRepository)

        AppRuntimeContext.initialize(application)
        // 悬浮窗需要判断本应用是否在前台，且后台拉起的服务也必须拿到正确初始值
        WindowRuntime.initializeForegroundTracking(application)
        AppVisibilityTracker.register(application)
        AppInfoRepository.initialize()

        RuleSubscriptionState.initialize(subscriptionRepository, ruleSubsConfigStore.observe())
        initA11yFeat()
        RuleLogRecorderRegistry.register(ruleLogRecorder)
        // 服务与引擎不持有仓库类型，通过函数引用注册采集入口
        RuleSnapshotCapture.register { ruleSnapshotRepository.capture() }
        // 特权服务生命周期跟随「后台常驻」开关；关闭时随进程退出，不再主动拉起应用
        PrivilegeOwnerLifecycle.configure(PrivilegeState.backgroundResident.value)
        initRulePrivilege()
        // 汇总无障碍、Shizuku 与 Root 三条通道状态，供规则、录制与后续模块共用
        PrivilegeState.initialize()
        RuleServiceController.initialize()
        // 「局部关闭」生效时按顶层应用维护无障碍服务运行状态
        RuleA11yServiceSynchronizer.start()
    }
}
