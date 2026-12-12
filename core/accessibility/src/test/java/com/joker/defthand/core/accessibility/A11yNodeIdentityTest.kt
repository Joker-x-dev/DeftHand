package com.joker.defthand.core.accessibility

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 节点稳定标识测试。
 *
 * 覆盖标识匹配规则与内容变化后的新鲜度判定，两个部分均为纯 JVM 逻辑。
 *
 * @author Joker.X
 */
class A11yNodeIdentityTest {

    /** 完全相同标识判定为同一节点。 */
    @Test
    fun `完全相同标识判定为同一节点`() {
        assertTrue(identity().matches(identity()))
    }

    /** 任一身份字段变化判定为不同节点。 */
    @Test
    fun `身份字段变化判定为不同节点`() {
        val base = identity()
        assertFalse(base.matches(identity(windowId = 2)))
        assertFalse(base.matches(identity(packageName = "com.other")))
        assertFalse(base.matches(identity(className = "android.widget.TextView")))
        assertFalse(base.matches(identity(password = true)))
        assertFalse(base.matches(identity(uniqueId = "u2")))
        assertFalse(base.matches(identity(text = "取消")))
        assertFalse(base.matches(identity(description = "关闭")))
    }

    /** 资源标识只在双方都提供时参与比较。 */
    @Test
    fun `资源标识缺失时不参与比较`() {
        assertTrue(identity(viewId = "").matches(identity(viewId = "com.example:id/ok")))
        assertFalse(identity(viewId = "com.example:id/ok").matches(identity(viewId = "com.example:id/cancel")))
    }

    /** 标识强度由唯一标识、文本与内容描述决定。 */
    @Test
    fun `标识强度由内容决定`() {
        assertTrue(identity().strong)
        assertTrue(identity(uniqueId = "", text = "", description = "返回").strong)
        assertFalse(identity(uniqueId = "", text = "", description = "").strong)
    }

    /** 唯一标识可以跳过内容变化校验。 */
    @Test
    fun `唯一标识可跳过内容变化`() {
        assertTrue(A11yIdentityFreshnessPolicy.canBypassContentChange(true, snapshotTruncated = true, identityMatchCount = 1))
    }

    /** 截断快照未使用唯一标识时不得跳过内容变化校验。 */
    @Test
    fun `截断快照未使用唯一标识时不得跳过内容变化`() {
        assertFalse(A11yIdentityFreshnessPolicy.canBypassContentChange(false, snapshotTruncated = true, identityMatchCount = 1))
        assertTrue(A11yIdentityFreshnessPolicy.canBypassContentChange(false, snapshotTruncated = false, identityMatchCount = 1))
    }

    /** 观察范围内存在重复标识时不得跳过内容变化校验。 */
    @Test
    fun `存在重复标识时不得跳过内容变化`() {
        assertFalse(A11yIdentityFreshnessPolicy.canBypassContentChange(true, snapshotTruncated = false, identityMatchCount = 2))
    }

    /**
     * 构造带默认值的节点标识。
     *
     * @param uniqueId 节点唯一标识
     * @param windowId 窗口标识
     * @param packageName 包名
     * @param className 类名
     * @param viewId 资源标识
     * @param text 节点文本
     * @param description 内容描述
     * @param password 是否密码输入框
     * @return 节点标识
     * @author Joker.X
     */
    private fun identity(
        uniqueId: String = "u1",
        windowId: Int = 1,
        packageName: String = "com.example",
        className: String = "android.widget.Button",
        viewId: String = "com.example:id/ok",
        text: String = "确定",
        description: String = "",
        password: Boolean = false,
    ): A11yNodeIdentity = A11yNodeIdentity(
        uniqueId = uniqueId,
        windowId = windowId,
        packageName = packageName,
        className = className,
        viewId = viewId,
        text = text,
        description = description,
        password = password,
    )
}
