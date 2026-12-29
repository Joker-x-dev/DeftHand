package com.joker.defthand.feature.demo.impl.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.joker.defthand.core.navigation.AppPageTransition
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 校验转场路由恢复和 Navigation 3 条目注册。 */
class MotionGraphTest {
    /** 列表沿用全局侧推，各详情独立选择预设，三种卡片分别绑定独立来源。 */
    @Test
    fun restoredRoutesKeepTheirOwnTransitions() {
        val provider = entryProvider<NavKey> { demoGraph { _ -> Unit } }
        val menu = provider(DemoRoutes.Motion())
        assertTrue(menu.metadata.isEmpty())
        val keys = AppPageTransition.entries.map { preset ->
            val route = DemoRoutes.Motion(preset)
            val encoded = Json.encodeToString(DemoRoutes.Motion.serializer(), route)
            val restored = Json.decodeFromString(DemoRoutes.Motion.serializer(), encoded)
            assertEquals(route, restored)
            val entry = provider(restored)
            val source = when (preset) {
                AppPageTransition.CardLift -> "demo.album.CardLift"
                AppPageTransition.Zoom -> "demo.album.Zoom"
                AppPageTransition.ContainerTransform -> "demo.album.ContainerTransform"
                else -> null
            }
            assertEquals(preset.metadata(source), entry.metadata)
            entry.contentKey
        }
        assertEquals(keys.size + 1, (keys + menu.contentKey).distinct().size)
    }

    /** 校验相同容器预设在卡片、列表和网格中分别返回原入口。 */
    @Test
    fun restoredOriginsBindDistinctSources() {
        val provider = entryProvider<NavKey> { demoGraph { _ -> Unit } }
        val preset = AppPageTransition.ContainerTransform
        val sources = DemoRoutes.MotionOrigin.entries.map { origin ->
            val route = DemoRoutes.Motion(preset, origin)
            val encoded = Json.encodeToString(DemoRoutes.Motion.serializer(), route)
            val restored = Json.decodeFromString(DemoRoutes.Motion.serializer(), encoded)
            assertEquals(route, restored)
            val source = requireNotNull(restored.sourceKey)
            assertEquals(preset.metadata(source), provider(restored).metadata)
            source
        }
        assertEquals(3, sources.distinct().size)
        val axis = DemoRoutes.Motion(AppPageTransition.SharedAxisX, DemoRoutes.MotionOrigin.Grid)
        assertEquals(AppPageTransition.SharedAxisX.metadata(), provider(axis).metadata)
    }
}
