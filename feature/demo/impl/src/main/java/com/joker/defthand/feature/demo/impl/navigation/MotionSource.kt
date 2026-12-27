package com.joker.defthand.feature.demo.impl.navigation

import com.joker.defthand.core.navigation.AppPageTransition
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes

/** 按入口区分转场来源，避免同屏同预设匹配到其他卡片。 */
internal val DemoRoutes.Motion.sourceKey: String?
    get() = transition?.takeIf { it.demoSource != null }?.let { preset ->
        when (origin) {
            DemoRoutes.MotionOrigin.Preset -> preset.demoSource
            DemoRoutes.MotionOrigin.ListItem -> "demo.list.${preset.name}"
            DemoRoutes.MotionOrigin.Grid -> "demo.grid.${preset.name}"
        }
    }

/** 每个容器预设独立匹配来源卡片及其封面。 */
internal val AppPageTransition.demoSource: String?
    get() = when (this) {
        AppPageTransition.CardLift, AppPageTransition.Zoom, AppPageTransition.ContainerTransform -> "demo.album.$name"
        else -> null
    }
