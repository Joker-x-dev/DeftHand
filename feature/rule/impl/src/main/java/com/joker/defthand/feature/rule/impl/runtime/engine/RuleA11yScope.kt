package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.feature.rule.api.state.RuleSettingsState

/**
 * 当前应用是否应使用无障碍通道。
 *
 * 自动化通道下可以按应用切换到无障碍，用于兼容无法通过 UiAutomation 操作的应用。
 *
 * @author Joker.X
 */
val currentAppUseA11y: Boolean
    get() = RuleSettingsState.storeFlow.value.useA11y ||
        topAppIdFlow.value in RuleSettingsState.actualA11yScopeAppList

/**
 * 当前应用是否被屏蔽匹配。
 *
 * @author Joker.X
 */
val currentAppBlocked: Boolean
    get() = RuleSettingsState.storeFlow.value.enableBlockA11yAppList &&
        topAppIdFlow.value in RuleSettingsState.actualBlockA11yAppList
