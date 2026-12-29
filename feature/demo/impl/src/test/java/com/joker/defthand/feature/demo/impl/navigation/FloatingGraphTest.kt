package com.joker.defthand.feature.demo.impl.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** 验证悬浮窗目录和各场景的导航恢复。 */
class FloatingGraphTest {
    /** 各场景恢复后仍能注册到不同的导航条目。 */
    @Test
    fun restoreWindowSamples() {
        val provider = entryProvider<NavKey> { demoGraph { _ -> Unit } }
        val menu = provider(DemoRoutes.Floating)
        val keys = DemoRoutes.WindowScene.entries.map { scene ->
            val route = DemoRoutes.WindowSample(scene)
            val serializer = DemoRoutes.WindowSample.serializer()
            val restored = Json.decodeFromString(serializer, Json.encodeToString(serializer, route))
            assertEquals(route, restored)
            provider(restored).contentKey
        }
        assertEquals(keys.size + 1, (keys + menu.contentKey).distinct().size)
    }
}
