package com.joker.defthand.buildlogic

/**
 * 装配层依赖的模块清单。
 *
 * 应用模块通过 `defthand.stack.core` 与 `defthand.stack.feature` 两个约定插件引入，
 * 模块路径集中在此处，重命名模块时只改这份清单与 settings。
 *
 * @author Joker.X
 */
internal object StackModules {

    /**
     * 核心能力模块。
     *
     * 装配层直接调用其中的导航、网络、存储、界面与系统能力。
     */
    val core: List<String> = listOf(
        ":core:accessibility",
        ":core:automation",
        ":core:data",
        ":core:designsystem",
        ":core:foundation",
        ":core:navigation",
        ":core:network",
        ":core:permission",
        ":core:resource",
        ":core:sdk",
        ":core:service",
        ":core:state",
        ":core:ui",
    )

    /**
     * 业务域模块。
     *
     * 实现层负责 Hilt 聚合与导航注册；契约层提供装配与导航直接引用的公开类型。
     */
    val feature: List<String> = listOf(
        // 实现
        ":feature:launch:impl",
        ":feature:common:impl",
        ":feature:auth:impl",
        ":feature:user:impl",
        ":feature:record:impl",
        ":feature:rule:impl",
        ":feature:market:impl",
        ":feature:ai:impl",
        ":feature:voicecontrol:impl",
        ":feature:main:impl",
        ":feature:system:impl",
        ":feature:demo:impl",
        // 契约
        ":feature:rule:api",
        ":feature:record:api",
        ":feature:market:api",
        ":feature:ai:api",
        ":feature:voicecontrol:api",
        ":feature:main:api",
    )
}
