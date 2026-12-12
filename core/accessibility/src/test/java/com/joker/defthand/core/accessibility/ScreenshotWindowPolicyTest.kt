package com.joker.defthand.core.accessibility

import kotlin.test.assertEquals
import org.junit.Test

/**
 * 截图窗口策略测试。
 *
 * 覆盖本应用覆盖层、显式排除包名、窗口类型排除与归属未知窗口的判定，
 * 以及整屏判定中「未知优先、无可采集窗口排除」的汇总规则。
 *
 * @author Joker.X
 */
class ScreenshotWindowPolicyTest {

    /** 本应用无障碍覆盖层不参与截图。 */
    @Test
    fun `本应用无障碍覆盖层判定为排除`() {
        val decision = ScreenshotWindowPolicy.decide(
            facts = facts(kind = ScreenshotWindowKind.ACCESSIBILITY_OVERLAY, resolvedPackage = OWN_PACKAGE),
            ownPackage = OWN_PACKAGE,
        )
        assertEquals(ScreenshotDecision.EXCLUDE, decision)
    }

    /** 其它应用的无障碍覆盖层参与截图。 */
    @Test
    fun `其它应用覆盖层参与采集`() {
        val decision = ScreenshotWindowPolicy.decide(
            facts = facts(kind = ScreenshotWindowKind.ACCESSIBILITY_OVERLAY, resolvedPackage = "com.other"),
            ownPackage = OWN_PACKAGE,
        )
        assertEquals(ScreenshotDecision.CAPTURE, decision)
    }

    /** 显式排除包名的窗口不参与截图。 */
    @Test
    fun `排除包名的窗口判定为排除`() {
        val decision = ScreenshotWindowPolicy.decide(
            facts = facts(resolvedPackage = "com.sensitive"),
            ownPackage = OWN_PACKAGE,
            excludedPackages = setOf("com.sensitive"),
        )
        assertEquals(ScreenshotDecision.EXCLUDE, decision)
    }

    /** 排除包名存在归属未知的前景窗口时阻断截图。 */
    @Test
    fun `归属未知的前景窗口阻断截图`() {
        val decision = ScreenshotWindowPolicy.decide(
            facts = facts(kind = ScreenshotWindowKind.APPLICATION, resolvedPackage = null),
            ownPackage = OWN_PACKAGE,
            excludedPackages = setOf("com.sensitive"),
        )
        assertEquals(ScreenshotDecision.BLOCK_UNKNOWN, decision)
    }

    /** 排除包名存在归属未知的非前景窗口时仍参与截图。 */
    @Test
    fun `归属未知的非前景窗口参与采集`() {
        val decision = ScreenshotWindowPolicy.decide(
            facts = facts(
                kind = ScreenshotWindowKind.OTHER,
                active = false,
                focused = false,
                resolvedPackage = null,
            ),
            ownPackage = OWN_PACKAGE,
            excludedPackages = setOf("com.sensitive"),
        )
        assertEquals(ScreenshotDecision.CAPTURE, decision)
    }

    /** 没有排除需求时归属未知窗口参与截图。 */
    @Test
    fun `没有排除需求时归属未知窗口参与采集`() {
        val decision = ScreenshotWindowPolicy.decide(
            facts = facts(resolvedPackage = null),
            ownPackage = OWN_PACKAGE,
        )
        assertEquals(ScreenshotDecision.CAPTURE, decision)
    }

    /** 排除窗口类型时不依赖包名解析结果。 */
    @Test
    fun `排除窗口类型判定为排除`() {
        val decision = ScreenshotWindowPolicy.decide(
            facts = facts(kind = ScreenshotWindowKind.INPUT_METHOD, resolvedPackage = null),
            ownPackage = OWN_PACKAGE,
            excludedKinds = setOf(ScreenshotWindowKind.INPUT_METHOD),
        )
        assertEquals(ScreenshotDecision.EXCLUDE, decision)
    }

    /** 整屏判定中未知窗口优先于可采集窗口。 */
    @Test
    fun `整屏判定存在未知窗口时阻断`() {
        val plan = ScreenshotWindowPolicy.plan(
            windows = listOf(
                facts(windowId = 1, resolvedPackage = "com.example"),
                facts(windowId = 2, resolvedPackage = null),
            ),
            ownPackage = OWN_PACKAGE,
            excludedPackages = setOf("com.sensitive"),
        )
        assertEquals(ScreenshotDecision.BLOCK_UNKNOWN, plan.decision)
        assertEquals(listOf(2), plan.unknownWindowIds)
        assertEquals(listOf(1), plan.captureWindowIds)
    }

    /** 整屏判定没有可采集窗口时排除。 */
    @Test
    fun `整屏判定没有可采集窗口时排除`() {
        val plan = ScreenshotWindowPolicy.plan(
            windows = listOf(facts(windowId = 1, kind = ScreenshotWindowKind.ACCESSIBILITY_OVERLAY, resolvedPackage = OWN_PACKAGE)),
            ownPackage = OWN_PACKAGE,
        )
        assertEquals(ScreenshotDecision.EXCLUDE, plan.decision)
        assertEquals(listOf(1), plan.excludedWindowIds)
    }

    /** 整屏判定存在可采集窗口时采集。 */
    @Test
    fun `整屏判定存在可采集窗口时采集`() {
        val plan = ScreenshotWindowPolicy.plan(
            windows = listOf(
                facts(windowId = 1, resolvedPackage = "com.example"),
                facts(windowId = 2, kind = ScreenshotWindowKind.ACCESSIBILITY_OVERLAY, resolvedPackage = OWN_PACKAGE),
            ),
            ownPackage = OWN_PACKAGE,
        )
        assertEquals(ScreenshotDecision.CAPTURE, plan.decision)
        assertEquals(listOf(1), plan.captureWindowIds)
        assertEquals(listOf(2), plan.excludedWindowIds)
    }

    /** 空窗口列表判定为没有可采集窗口。 */
    @Test
    fun `空窗口列表判定为排除`() {
        val plan = ScreenshotWindowPolicy.plan(emptyList(), OWN_PACKAGE)
        assertEquals(ScreenshotDecision.EXCLUDE, plan.decision)
    }

    /**
     * 构造带默认值的窗口属性。
     *
     * @param windowId 窗口标识
     * @param kind 窗口类型
     * @param active 是否活动窗口
     * @param focused 是否持有焦点
     * @param resolvedPackage 包名
     * @param layer 窗口层级
     * @return 窗口属性
     * @author Joker.X
     */
    private fun facts(
        windowId: Int = 1,
        kind: ScreenshotWindowKind = ScreenshotWindowKind.APPLICATION,
        active: Boolean = true,
        focused: Boolean = true,
        resolvedPackage: String? = "com.example",
        layer: Int = 0,
    ): ScreenshotWindowFacts = ScreenshotWindowFacts(
        windowId = windowId,
        kind = kind,
        active = active,
        focused = focused,
        resolvedPackage = resolvedPackage,
        layer = layer,
    )

    /** 测试用本应用包名。 */
    private companion object {

        /** 本应用包名。 */
        const val OWN_PACKAGE = "com.joker.defthand"
    }
}
