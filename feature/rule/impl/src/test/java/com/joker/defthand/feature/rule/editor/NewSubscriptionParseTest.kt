package com.joker.defthand.feature.rule.editor

import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 新建订阅落盘后的解析回归。
 *
 * 复现：编辑模式写入的应用在界面上不显示（订阅卡片显示 0 应用），但文件里确实有。
 * 这里直接把文件内容交给解析器，确认应用条目是否能被解析出来。
 *
 * @author Joker.X
 */
class NewSubscriptionParseTest {

    /** 与设备上 files/subscription/-1.json5 一致的内容。 */
    private val content = """
        {
          id: -1,
          name: '',
          version: 1,
          globalGroups: [
            {
              key: 0,
              name: 'MAESTRO-全局组',
              enable: true,
              rules: [],
              apps: [],
            },
          ],
          categories: [],
          apps: [
            {
              id: 'com.android.internal.systemui.navbar.twobutton',
              name: '2 Button Navigation Bar',
              groups: [],
            },
          ],
        }
    """.trimIndent()

    @Test
    fun appEntryParsesFromWrittenSubscription() {
        val subscription = SubscriptionJson5.decode(content)
        assertEquals("应用条目必须能被解析出来", 1, subscription.apps.size)
        assertEquals(1, subscription.globalGroups.size)
    }
}
