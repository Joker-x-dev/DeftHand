package com.joker.defthand.feature.ai.impl.runtime.perception

import android.graphics.Rect
import java.util.IdentityHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 界面结构差分测试。
 *
 * 锁定按内容对齐的差分规则：拨开关、勾选只算控件状态变化，滚动重排只算换位置，
 * 同一个输入框换字只算编辑，避免整屏文字拼接带来的误判。
 *
 * @author Joker.X
 */
class InterfaceDiffTest {

    /** 测试元素的控件状态，按元素实例记录，规避元素模型字段的落地顺序。 */
    private val states = IdentityHashMap<ScreenElement, Set<String>>()

    /** 测试元素的输入焦点，按元素实例记录，规避元素模型字段的落地顺序。 */
    private val focus = IdentityHashMap<ScreenElement, Boolean>()

    @Test
    fun `完全相同的界面应判为无变化`() {
        val before = listOf(element(text = "设置"), element(text = "网络"), element(text = "关于"))
        val after = listOf(
            element(text = "设置"),
            element(text = "网络"),
            element(text = "关于"),
        )
        val diff = between(before, after)
        assertTrue(diff.none)
        assertEquals(0, diff.changes)
        assertEquals(3, diff.total)
    }

    @Test
    fun `两个空列表应判为无变化`() {
        val diff = between(emptyList(), emptyList())
        assertTrue(diff.none)
        assertEquals(0, diff.total)
    }

    @Test
    fun `新增一个元素应只计新增`() {
        val before = listOf(element(text = "设置"), element(text = "网络"))
        val diff = between(before, before + element(text = "通知"))
        assertEquals(1, diff.added)
        assertEquals(0, diff.removed)
        assertFalse(diff.none)
    }

    @Test
    fun `消失一个元素应只计删除`() {
        val before = listOf(element(text = "设置"), element(text = "网络"))
        val diff = between(before, listOf(element(text = "设置")))
        assertEquals(1, diff.removed)
        assertEquals(0, diff.added)
        assertFalse(diff.none)
    }

    @Test
    fun `只拨动开关应计为状态变化而非无变化`() {
        val before = listOf(element(text = "蓝牙", checked = false))
        val after = listOf(element(text = "蓝牙", checked = true))
        val diff = between(before, after)
        assertEquals(1, diff.toggled)
        assertEquals(0, diff.moved)
        assertEquals(0, diff.edited)
        assertFalse(diff.none)
    }

    @Test
    fun `元素换位置应计为移动`() {
        val before = listOf(element(text = "确定", top = 0))
        val after = listOf(element(text = "确定", top = 400))
        val diff = between(before, after)
        assertEquals(1, diff.moved)
        assertEquals(0, diff.added)
        assertEquals(0, diff.removed)
    }

    @Test
    fun `输入框换字应计为编辑`() {
        val before = listOf(element(text = "abc", resourceId = "search", className = "EditText", editable = true))
        val after = listOf(
            element(text = "abcd", resourceId = "search", className = "EditText", editable = true, left = 40, right = 140)
        )
        val diff = between(before, after)
        assertEquals(1, diff.edited)
        assertEquals(0, diff.added)
        assertEquals(0, diff.removed)
    }

    @Test
    fun `相距过远的两个输入框不应配对为编辑`() {
        val before = listOf(element(text = "abc", resourceId = "search", editable = true))
        val after = listOf(element(text = "abcd", resourceId = "search", editable = true, left = 900, right = 1000))
        val diff = between(before, after)
        assertEquals(0, diff.edited)
        assertEquals(1, diff.added)
        assertEquals(1, diff.removed)
    }

    @Test
    fun `焦点转移应被识别`() {
        val before = listOf(
            element(text = "账号", editable = true, focused = true),
            element(text = "密码", editable = true, top = 100),
        )
        val after = listOf(
            element(text = "账号", editable = true),
            element(text = "密码", editable = true, top = 100, focused = true),
        )
        val diff = between(before, after)
        assertTrue(diff.focusMoved)
        assertFalse(diff.none)
        assertEquals(0, diff.changes)
    }

    @Test
    fun `两侧都没有焦点时应判为焦点未动`() {
        val before = listOf(element(text = "账号", editable = true), element(text = "密码", editable = true, top = 100))
        val after = listOf(element(text = "账号", editable = true), element(text = "密码", editable = true, top = 100))
        val diff = between(before, after)
        assertFalse(diff.focusMoved)
        assertTrue(diff.none)
    }

    @Test
    fun `焦点消失也应判为焦点移动`() {
        val before = listOf(element(text = "账号", editable = true, focused = true))
        val after = listOf(element(text = "账号", editable = true))
        val diff = between(before, after)
        assertTrue(diff.focusMoved)
        assertEquals(0, diff.changes)
    }

    @Test
    fun `半数元素变化应判为明显变化`() {
        val before = (1..10).map { element(text = "条目$it", top = it * 50) }
        val diff = between(before, before.take(5))
        assertEquals(5, diff.removed)
        assertTrue(diff.major)
    }

    @Test
    fun `二十个元素里只变一个不应判为明显变化`() {
        val before = (1..20).map { element(text = "条目$it", top = it * 50) }
        val diff = between(before, before.drop(1))
        assertEquals(1, diff.removed)
        assertEquals(20, diff.total)
        assertFalse(diff.major)
    }

    @Test
    fun `变化数达到下限时应判为明显变化`() {
        val before = (1..6).map { element(text = "条目$it", top = it * 50) }
        val diff = between(before, before.drop(3))
        assertEquals(3, diff.changes)
        assertTrue(diff.major)
    }

    @Test
    fun `无信息量的容器不应参与差分`() {
        val before = listOf(element(text = "设置"))
        val after = before + element() + element(desc = "提示", clickable = true)
        val diff = between(before, after)
        assertEquals(1, diff.added)
        assertEquals(2, diff.total)
    }

    @Test
    fun `变化数应为各类变化之和`() {
        val before = listOf(
            element(text = "开关", checked = false),
            element(text = "旧条目"),
            element(text = "输入框", resourceId = "input", editable = true),
        )
        val after = listOf(
            element(text = "开关", checked = true),
            element(text = "新条目"),
            element(text = "输入框内容", resourceId = "input", editable = true),
        )
        val diff = between(before, after)
        assertEquals(1, diff.toggled)
        assertEquals(1, diff.added)
        assertEquals(1, diff.removed)
        assertEquals(1, diff.edited)
        assertEquals(diff.added + diff.removed + diff.moved + diff.edited + diff.toggled, diff.changes)
        assertFalse(diff.none)
    }

    @Test
    fun `换应用应判为换了地方`() {
        val diff = between(listOf(element(text = "设置")), listOf(element(text = "设置")))
        assertEquals(EffectKind.PLACE_CHANGED, InterfaceDiff.classify(diff, packageChanged = true))
    }

    @Test
    fun `没有变化应判为无效果`() {
        val diff = between(listOf(element(text = "设置")), listOf(element(text = "设置")))
        assertTrue(diff.none)
        assertEquals(EffectKind.NO_EFFECT, InterfaceDiff.classify(diff, packageChanged = false))
    }

    @Test
    fun `明显变化应判为完成`() {
        val before = (1..10).map { element(text = "条目$it", top = it * 50) }
        val diff = between(before, before.take(5))
        assertTrue(diff.major)
        assertEquals(EffectKind.DONE, InterfaceDiff.classify(diff, packageChanged = false))
    }

    @Test
    fun `小变化应判为局部变化`() {
        val before = (1..20).map { element(text = "条目$it", top = it * 50) }
        val diff = between(before, before.drop(1))
        assertEquals(EffectKind.SMALL_CHANGE, InterfaceDiff.classify(diff, packageChanged = false))
    }

    @Test
    fun `明显变化门槛按变化占比与下限取大者`() {
        assertEquals(3, max(InterfaceDiff.MAJOR_MIN, ceil(10 * InterfaceDiff.MAJOR_SHARE).toInt()))
        assertEquals(9, max(InterfaceDiff.MAJOR_MIN, ceil(30 * InterfaceDiff.MAJOR_SHARE).toInt()))
    }

    /**
     * 按测试记录的控件状态与输入焦点计算差分。
     *
     * @param before 动作前的元素表
     * @param after 动作后的元素表
     * @return 前后界面的结构差分
     * @author Joker.X
     */
    private fun between(before: List<ScreenElement>, after: List<ScreenElement>): InterfaceDiff =
        InterfaceDiff.between(
            before = before,
            after = after,
            statesOf = { element -> states[element].orEmpty() },
            focusedOf = { element -> focus[element] == true },
        )

    /**
     * 构造屏幕元素。
     *
     * @param text 显示文本
     * @param desc 内容描述
     * @param resourceId 资源标识
     * @param className 控件类名
     * @param left 左边界
     * @param top 上边界
     * @param right 右边界
     * @param bottom 下边界
     * @param clickable 是否可点击
     * @param editable 是否可输入
     * @param checked 开关是否处于勾选状态
     * @param focused 是否持有输入焦点
     * @return 屏幕元素
     * @author Joker.X
     */
    private fun element(
        text: String? = null,
        desc: String? = null,
        resourceId: String? = null,
        className: String? = null,
        left: Int = 0,
        top: Int = 0,
        right: Int = 100,
        bottom: Int = 40,
        clickable: Boolean = false,
        editable: Boolean = false,
        checked: Boolean = false,
        focused: Boolean = false,
    ): ScreenElement {
        val bounds = Rect().apply {
            this.left = left
            this.top = top
            this.right = right
            this.bottom = bottom
        }
        val element = ScreenElement(
            index = 0,
            text = text,
            desc = desc,
            bounds = bounds,
            source = ElementSource.NODE,
            clickable = clickable,
            editable = editable,
            resourceId = resourceId,
            className = className,
        )
        states[element] = if (checked) setOf("checked") else emptySet()
        focus[element] = focused
        return element
    }
}
