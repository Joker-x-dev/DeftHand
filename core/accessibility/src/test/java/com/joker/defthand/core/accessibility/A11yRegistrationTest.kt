package com.joker.defthand.core.accessibility

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 无障碍服务登记边界测试。
 */
class A11yRegistrationTest {
    /** 自动恢复和等待已有绑定的请求均不得写回组件。 */
    @Test
    fun onlyExplicitMissingRegistrationCanWrite() {
        assertFalse(mayRegisterService(userRequested = false, registered = false))
        assertFalse(mayRegisterService(userRequested = false, registered = true))
        assertFalse(mayRegisterService(userRequested = true, registered = true))
        assertTrue(mayRegisterService(userRequested = true, registered = false))
    }
}
