package com.joker.defthand.feature.rule.api.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 订阅 JSON5 编解码测试。
 *
 * 编辑模式会反复「读取正文 → 修改 → 写回」，因此写回必须满足两个前提：
 * 一是解析阶段不能静默丢弃 gkd 允许的压缩写法与旧版字段，二是编码阶段能够完整还原正文结构。
 * 本测试以真实订阅文件做往返校验，锁住这两条不变量。
 *
 * @author Joker.X
 */
class SubscriptionJson5Test {

    @Test
    fun realSubscriptionRoundTripsWithoutStructureLoss() {
        val source = readResource("/mrlc-v152.json5")
        val original = SubscriptionJson5.decode(source)

        // 真实订阅必须解析出完整结构，压缩写法或旧字段都不能被丢弃。
        assertTrue(original.categories.isNotEmpty(), "真实订阅应解析出规则类别")
        assertTrue(original.globalGroups.isNotEmpty(), "真实订阅应解析出全局规则组")
        assertTrue(original.apps.isNotEmpty(), "真实订阅应解析出应用规则组")
        assertTrue(original.rulesSize > 0, "真实订阅应解析出规则")

        val encoded = SubscriptionJson5.encode(original)
        val decoded = SubscriptionJson5.decode(encoded)

        // 结构相等即代表正文未丢失字段，也是编辑模式写回安全的依据。
        assertEquals(original, decoded)
        assertEquals(original.categories, decoded.categories)
        assertEquals(original.globalGroups, decoded.globalGroups)
        assertEquals(original.apps, decoded.apps)
        assertEquals(original.rulesSize, decoded.rulesSize)
    }

    @Test
    fun encodedTextKeepsGkdJson5Format() {
        val original = SubscriptionJson5.decode(readResource("/mrlc-v152.json5"))
        val encoded = SubscriptionJson5.encode(original)

        // 与 gkd 写回配置保持一致：两空格缩进、尾逗号、单引号、非引号键名。
        assertTrue(encoded.startsWith("{\n  "), "编码结果应使用两空格缩进")
        assertTrue(encoded.contains(",\n}"), "编码结果应保留尾逗号")
        assertTrue(encoded.contains("id:"), "编码结果应使用非引号键名")
        assertTrue(encoded.contains("'"), "编码结果应使用单引号字符串")
    }

    @Test
    fun optionalNullFieldsAreOmittedFromEncodedText() {
        val subscription = SubscriptionJson5.decode("{ id: -5, name: '空字段订阅', version: 1 }")
        val encoded = SubscriptionJson5.encode(subscription)

        // 未填写的可选字段不落盘，避免写回后订阅文件被大量 null 字段污染。
        assertFalse(encoded.contains("author"), "未填写的 author 不应出现在编码结果中")
        assertFalse(encoded.contains("updateUrl"), "未填写的 updateUrl 不应出现在编码结果中")
        assertFalse(encoded.contains("supportUri"), "未填写的 supportUri 不应出现在编码结果中")
        assertFalse(encoded.contains("checkUpdateUrl"), "未填写的 checkUpdateUrl 不应出现在编码结果中")
    }

    @Test
    fun compressedGroupAndRuleFormsAreParsed() {
        val source = """
            {
              id: -1,
              name: '压缩写法',
              version: 1,
              apps: [
                {
                  id: 'com.example.app',
                  groups: {
                    key: 0,
                    name: '开屏广告-弹窗',
                    rules: ['[text="a"]', '[text="b"]']
                  }
                }
              ]
            }
        """.trimIndent()

        val subscription = SubscriptionJson5.decode(source)
        val groups = subscription.getAppGroups("com.example.app")

        assertEquals(1, groups.size, "单个规则组对象未包在数组中时也应被解析")
        assertEquals(2, groups.first().rules.size, "字符串数组形式的规则应各包装成一条规则")
        assertEquals(
            listOf("[text=\"a\"]"),
            groups.first().rules[0].matches,
            "压缩写法等价于只声明 matches",
        )
        assertEquals(listOf("[text=\"b\"]"), groups.first().rules[1].matches)
        assertTrue(groups.first().valid, "压缩写法解析出的规则组应通过选择器校验")
    }

    @Test
    fun scalarRuleFormIsParsed() {
        val source = """
            {
              id: -2,
              name: '单规则压缩',
              version: 1,
              apps: [{ id: 'com.example.app', groups: [{ key: 3, name: '组', rules: '[text="x"]' }] }]
            }
        """.trimIndent()

        val groups = SubscriptionJson5.decode(source).getAppGroups("com.example.app")

        assertEquals(1, groups.size)
        assertEquals(1, groups.first().rules.size, "标量形式的规则应包装成一条规则")
        assertEquals(listOf("[text=\"x\"]"), groups.first().rules.first().matches)
    }

    @Test
    fun legacyVersionMatcherFieldsAreRead() {
        val source = """
            {
              id: -3,
              name: '旧版版本字段',
              version: 1,
              apps: [
                {
                  id: 'com.example.app',
                  groups: [{
                    key: 0,
                    name: '组',
                    versionCodes: [10, 20],
                    excludeVersionCodes: [30],
                    versionNames: ['1.0.0'],
                    excludeVersionNames: ['2.0.0'],
                    rules: [{ matches: '[text="a"]', versionCodes: [40], excludeVersionCodes: [50] }]
                  }]
                }
              ]
            }
        """.trimIndent()

        val group = SubscriptionJson5.decode(source).getAppGroups("com.example.app").single()

        // 旧字段必须折算成匹配器，否则编辑写回会永久丢失版本约束。
        val groupVersionCode = assertNotNull(group.versionCode, "规则组应读取旧版 versionCodes")
        assertEquals(listOf(10, 20), groupVersionCode.include)
        assertEquals(listOf(30), groupVersionCode.exclude)
        val groupVersionName = assertNotNull(group.versionName, "规则组应读取旧版 versionNames")
        assertEquals(listOf("1.0.0"), groupVersionName.include)
        assertEquals(listOf("2.0.0"), groupVersionName.exclude)

        val ruleVersionCode = assertNotNull(group.rules.single().versionCode, "规则应读取旧版 versionCodes")
        assertEquals(listOf(40), ruleVersionCode.include)
        assertEquals(listOf(50), ruleVersionCode.exclude)
    }

    @Test
    fun newVersionMatcherTakesPrecedenceOverLegacyFields() {
        val source = """
            {
              id: -4,
              name: '新旧字段并存',
              version: 1,
              apps: [
                {
                  id: 'com.example.app',
                  groups: [{
                    key: 0,
                    name: '组',
                    versionCode: { minimum: 1, maximum: 9 },
                    versionCodes: [99],
                    rules: [{ matches: '[text="a"]' }]
                  }]
                }
              ]
            }
        """.trimIndent()

        val versionCode = assertNotNull(
            SubscriptionJson5.decode(source).getAppGroups("com.example.app").single().versionCode,
        )

        assertEquals(1, versionCode.minimum, "新字段存在时应优先使用新字段")
        assertEquals(9, versionCode.maximum)
        assertEquals(null, versionCode.include)
    }

    /**
     * 读取测试资源文本。
     *
     * @param name 资源绝对路径
     * @return 资源内容
     * @author Joker.X
     */
    private fun readResource(name: String): String {
        val stream = checkNotNull(SubscriptionJson5Test::class.java.getResourceAsStream(name)) {
            "缺少测试资源 $name"
        }
        return stream.bufferedReader().use { it.readText() }
    }
}
