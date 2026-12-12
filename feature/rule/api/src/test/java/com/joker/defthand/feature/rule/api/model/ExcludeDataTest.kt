package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.model.ExcludeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 规则组排除配置的解析、序列化与切换测试。
 *
 * @author Joker.X
 */
class ExcludeDataTest {

    /**
     * 空文本应解析为空配置。
     *
     * @author Joker.X
     */
    @Test
    fun parseBlankReturnsEmpty() {
        listOf(null, "", "   \n  \n").forEach { input ->
            val data = ExcludeData.parse(input)
            assertTrue(data.appIds.isEmpty())
            assertTrue(data.activityIds.isEmpty())
        }
    }

    /**
     * 不带前缀的合法包名应解析为排除应用。
     *
     * @author Joker.X
     */
    @Test
    fun parsePlainAppIdIsExcluded() {
        val data = ExcludeData.parse("com.foo.bar")
        assertEquals(true, data.appIds["com.foo.bar"])
        assertTrue(data.excludeAppIds.contains("com.foo.bar"))
        assertTrue(data.includeAppIds.isEmpty())
    }

    /**
     * 带感叹号的合法包名应解析为强制启用。
     *
     * @author Joker.X
     */
    @Test
    fun parseBangPrefixIsForcedInclude() {
        val data = ExcludeData.parse("!com.foo.bar")
        assertEquals(false, data.appIds["com.foo.bar"])
        assertTrue(data.includeAppIds.contains("com.foo.bar"))
        assertTrue(data.excludeAppIds.isEmpty())
    }

    /**
     * 包名与界面名组合应解析为界面级排除。
     *
     * @author Joker.X
     */
    @Test
    fun parseAppIdWithActivityIsActivityExclude() {
        val data = ExcludeData.parse("com.foo.bar/com.foo.bar.MainActivity")
        assertTrue(data.appIds.isEmpty())
        assertTrue(data.activityIds.contains("com.foo.bar" to "com.foo.bar.MainActivity"))
    }

    /**
     * 非法包名应被跳过，合法项仍然保留。
     *
     * @author Joker.X
     */
    @Test
    fun parseSkipsInvalidAppId() {
        val data = ExcludeData.parse("nodot\n1bad.app\ncom.foo.bar")
        assertEquals(setOf("com.foo.bar"), data.appIds.keys)
    }

    /**
     * 多个条目之间以空行分隔且互不影响。
     *
     * @author Joker.X
     */
    @Test
    fun parseMultipleEntries() {
        val data = ExcludeData.parse(
            """
            com.foo.bar

            !com.baz.qux

            com.foo.bar/com.foo.bar.MainActivity
            """.trimIndent(),
        )
        assertEquals(2, data.appIds.size)
        assertEquals(1, data.activityIds.size)
        assertTrue(data.excludeAppIds.contains("com.foo.bar"))
        assertTrue(data.includeAppIds.contains("com.baz.qux"))
    }

    /**
     * 序列化应能区分排除与强制启用，并能还原界面排除项。
     *
     * @author Joker.X
     */
    @Test
    fun stringifyDistinguishesExcludeAndInclude() {
        val data = ExcludeData.parse("com.foo.bar\n!com.baz.qux\ncom.foo.bar/com.foo.bar.MainActivity")
        val text = data.stringify()
        assertTrue(text.contains("com.foo.bar"))
        assertTrue(text.contains("!com.baz.qux"))
        assertTrue(text.contains("com.foo.bar/com.foo.bar.MainActivity"))

        val reparsed = ExcludeData.parse(text)
        assertTrue(reparsed.excludeAppIds.contains("com.foo.bar"))
        assertTrue(reparsed.includeAppIds.contains("com.baz.qux"))
        assertTrue(reparsed.activityIds.contains("com.foo.bar" to "com.foo.bar.MainActivity"))
    }

    /**
     * 指定应用时只输出该应用的界面排除项。
     *
     * @author Joker.X
     */
    @Test
    fun stringifyWithAppIdOnlyReturnsItsActivities() {
        val data = ExcludeData.parse(
            "com.foo.bar/com.foo.bar.MainActivity\ncom.other.one/com.other.one.MainActivity",
        )
        val text = data.stringify("com.foo.bar")
        assertTrue(text.contains("com.foo.bar.MainActivity"))
        assertFalse(text.contains("com.other.one.MainActivity"))
    }

    /**
     * 序列化不携带应用前缀的界面文本时按单应用解析。
     *
     * @author Joker.X
     */
    @Test
    fun parseWithAppIdPrefixesEachLine() {
        val data = ExcludeData.parse("com.foo.bar.MainActivity\ncom.foo.bar.DetailActivity", "com.foo.bar")
        assertEquals(2, data.activityIds.size)
        assertTrue(data.activityIds.contains("com.foo.bar" to "com.foo.bar.MainActivity"))
        assertTrue(data.activityIds.contains("com.foo.bar" to "com.foo.bar.DetailActivity"))
    }

    /**
     * 切换应用状态应在排除与强制启用之间往返。
     *
     * @author Joker.X
     */
    @Test
    fun switchAppTogglesBetweenExcludeAndInclude() {
        val excluded = ExcludeData.parse("com.foo.bar")
        val included = excluded.switch("com.foo.bar")
        assertEquals(false, included.appIds["com.foo.bar"])

        val backToExcluded = included.switch("com.foo.bar")
        assertEquals(true, backToExcluded.appIds["com.foo.bar"])
    }

    /**
     * 切换界面状态应在集合中往返。
     *
     * @author Joker.X
     */
    @Test
    fun switchActivityTogglesSetMembership() {
        val empty = ExcludeData.parse(null)
        val added = empty.switch("com.foo.bar", "com.foo.bar.MainActivity")
        assertTrue(added.activityIds.contains("com.foo.bar" to "com.foo.bar.MainActivity"))

        val removed = added.switch("com.foo.bar", "com.foo.bar.MainActivity")
        assertTrue(removed.activityIds.isEmpty())
    }

    /**
     * 清除指定应用只移除该应用条目。
     *
     * @author Joker.X
     */
    @Test
    fun clearRemovesOnlyTargetApp() {
        val data = ExcludeData.parse("com.foo.bar\ncom.baz.qux")
        val cleared = data.clear("com.foo.bar")
        assertFalse(cleared.appIds.containsKey("com.foo.bar"))
        assertTrue(cleared.appIds.containsKey("com.baz.qux"))
    }
}
