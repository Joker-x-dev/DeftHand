package com.joker.defthand.core.accessibility

import kotlin.test.assertEquals
import org.junit.Test

/**
 * 包窗口可见性判定测试。
 *
 * 覆盖可见、消失与未知三条分支，重点验证归属未知的前景窗口不会被当成窗口消失。
 *
 * @author Joker.X
 */
class PackageWindowVisibilityTest {

    /** 目标包名窗口可读时判定为可见。 */
    @Test
    fun `目标包名窗口可读时可见`() {
        val visibility = resolvePackageWindowVisibility(
            packageName = "com.example",
            windows = listOf(facts(packageName = "com.example")),
        )
        assertEquals(PackageWindowVisibility.VISIBLE, visibility)
    }

    /** 全部窗口可读且都不匹配时判定为消失。 */
    @Test
    fun `全部窗口可读且不匹配时消失`() {
        val visibility = resolvePackageWindowVisibility(
            packageName = "com.example",
            windows = listOf(facts(packageName = "com.other"), facts(packageName = "com.other2")),
        )
        assertEquals(PackageWindowVisibility.GONE, visibility)
    }

    /** 没有窗口时判定为未知。 */
    @Test
    fun `没有窗口时判定为未知`() {
        assertEquals(PackageWindowVisibility.UNKNOWN, resolvePackageWindowVisibility("com.example", emptyList()))
    }

    /** 根节点不可读的前景窗口使结果未知。 */
    @Test
    fun `根节点不可读的前景窗口使结果未知`() {
        val visibility = resolvePackageWindowVisibility(
            packageName = "com.example",
            windows = listOf(facts(packageName = "com.other"), facts(rootAvailable = false, packageName = null)),
        )
        assertEquals(PackageWindowVisibility.UNKNOWN, visibility)
    }

    /** 根节点不可读的非前景窗口不影响消失判定。 */
    @Test
    fun `根节点不可读的非前景窗口不影响消失判定`() {
        val visibility = resolvePackageWindowVisibility(
            packageName = "com.example",
            windows = listOf(
                facts(packageName = "com.other"),
                facts(
                    rootAvailable = false,
                    packageName = null,
                    isApplicationWindow = false,
                    active = false,
                    focused = false,
                ),
            ),
        )
        assertEquals(PackageWindowVisibility.GONE, visibility)
    }

    /** 根节点可读但包名缺失时仍算已检查窗口。 */
    @Test
    fun `根节点可读但包名缺失时仍算已检查窗口`() {
        val visibility = resolvePackageWindowVisibility(
            packageName = "com.example",
            windows = listOf(facts(packageName = null)),
        )
        assertEquals(PackageWindowVisibility.GONE, visibility)
    }

    /**
     * 构造带默认值的窗口属性。
     *
     * @param rootAvailable 根节点是否可读
     * @param packageName 包名
     * @param isApplicationWindow 是否应用窗口
     * @param active 是否活动窗口
     * @param focused 是否持有焦点
     * @return 窗口属性
     * @author Joker.X
     */
    private fun facts(
        rootAvailable: Boolean = true,
        packageName: String? = "com.example",
        isApplicationWindow: Boolean = true,
        active: Boolean = true,
        focused: Boolean = true,
    ): PackageWindowFacts = PackageWindowFacts(
        rootAvailable = rootAvailable,
        packageName = packageName,
        isApplicationWindow = isApplicationWindow,
        active = active,
        focused = focused,
    )
}
