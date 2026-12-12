package com.joker.defthand.core.permission

import com.joker.defthand.core.accessibility.A11yPresence
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 能力校验测试。
 *
 * 各入口按模式声明的必须能力校验，多校验一项会拦住本不需要该能力的入口。
 *
 * @author Joker.X
 */
class CapabilityStateTest {

    /** 灵动岛入口只校验无障碍，不受应用列表限制。 */
    @Test
    fun `灵动岛入口只校验无障碍`() {
        assertFalse(Capability.APP_LIST in PermissionMode.AI_ISLAND.required)
        try {
            A11yPresence.update(false)
            assertFalse(CapabilityState.isReady(PermissionMode.AI_ISLAND))
            A11yPresence.update(true)
            assertTrue(CapabilityState.isReady(PermissionMode.AI_ISLAND))
        } finally {
            A11yPresence.update(false)
        }
    }
}
