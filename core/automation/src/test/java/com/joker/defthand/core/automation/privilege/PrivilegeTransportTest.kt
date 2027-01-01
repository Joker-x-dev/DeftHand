package com.joker.defthand.core.automation.privilege

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Test

/** 外部接入与主动连接交接期间的自动重连策略。 */
class PrivilegeTransportTest {
    /** 外部接入不继承直接 Root 或其他主动启动方式，启动未完成时保留原记录。 */
    @Test
    fun externalConnectionInvalidatesKnownTransport() {
        for (previous in PrivilegeTransport.entries) {
            for (current in PrivilegeTransport.entries) {
                assertFalse(current.invalidatesReconnect(starting = true, previous = previous))
                assertEquals(
                    current == PrivilegeTransport.UNKNOWN && previous != PrivilegeTransport.UNKNOWN,
                    current.invalidatesReconnect(starting = false, previous = previous),
                )
            }
        }
    }
}
