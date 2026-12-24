package com.joker.defthand.feature.rule.impl.editor.component

import com.joker.defthand.feature.rule.impl.view.SnapshotConfigDraft
import com.joker.defthand.feature.rule.impl.view.SnapshotConfigError
import com.joker.defthand.feature.rule.impl.view.validateSnapshotConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 规则编辑弹层表单校验测试。
 *
 * 覆盖类别、版本匹配器与截屏快照触发配置三个多字段弹层的字段错误与首错定位。
 *
 * @author Joker.X
 */
class RuleEditorSheetValidationTest {

    @Test
    fun categoryAllowsBlankNameOnCreate() {
        val errors = validateCategory(RuleEditorCategoryDraft(name = "", keyText = ""), editing = false)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun categoryRequiresNameOnEdit() {
        val errors = validateCategory(RuleEditorCategoryDraft(name = "  ", keyText = "0"), editing = true)
        assertEquals(mapOf(0 to RuleEditorCategoryError.NAME_REQUIRED), errors)
    }

    @Test
    fun categoryRejectsNonIntegerKey() {
        val errors = validateCategory(RuleEditorCategoryDraft(name = "开屏广告", keyText = "abc"), editing = true)
        assertEquals(mapOf(1 to RuleEditorCategoryError.KEY_INVALID), errors)
    }

    @Test
    fun categoryAcceptsIntegerKey() {
        val errors = validateCategory(RuleEditorCategoryDraft(name = "开屏广告", keyText = "12"), editing = true)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun versionNameMatcherRejectsInvalidRegex() {
        val errors = validateMatcher(
            draft = RuleEditorMatcherDraft(minimum = "", maximum = "", pattern = "[", include = "", exclude = ""),
            kind = RuleEditorMatcherKind.VersionName,
        )
        assertEquals(mapOf(RuleEditorMatcherError.PATTERN_INVALID to Unit), errors)
    }

    @Test
    fun versionNameMatcherAcceptsValidRegex() {
        val errors = validateMatcher(
            draft = RuleEditorMatcherDraft(minimum = "", maximum = "", pattern = "^1\\.0", include = "", exclude = ""),
            kind = RuleEditorMatcherKind.VersionName,
        )
        assertTrue(errors.isEmpty())
    }

    @Test
    fun versionCodeMatcherRejectsNonIntegerBounds() {
        val errors = validateMatcher(
            draft = RuleEditorMatcherDraft(minimum = "a", maximum = "b", pattern = "", include = "", exclude = ""),
            kind = RuleEditorMatcherKind.VersionCode,
        )
        assertEquals(
            setOf(RuleEditorMatcherError.MINIMUM_INVALID, RuleEditorMatcherError.MAXIMUM_INVALID),
            errors.keys,
        )
    }

    @Test
    fun versionCodeMatcherRejectsReversedRange() {
        val errors = validateMatcher(
            draft = RuleEditorMatcherDraft(minimum = "10", maximum = "2", pattern = "", include = "", exclude = ""),
            kind = RuleEditorMatcherKind.VersionCode,
        )
        assertEquals(setOf(RuleEditorMatcherError.RANGE_INVALID), errors.keys)
    }

    @Test
    fun versionCodeMatcherValidatesValueLines() {
        val errors = validateMatcher(
            draft = RuleEditorMatcherDraft(minimum = "1", maximum = "10", pattern = "", include = "1\n2", exclude = "x"),
            kind = RuleEditorMatcherKind.VersionCode,
        )
        assertEquals(setOf(RuleEditorMatcherError.EXCLUDE_INVALID), errors.keys)
    }

    @Test
    fun versionCodeMatcherAcceptsValidDraft() {
        val errors = validateMatcher(
            draft = RuleEditorMatcherDraft(minimum = "1", maximum = "10", pattern = "", include = "2\n3", exclude = "4"),
            kind = RuleEditorMatcherKind.VersionCode,
        )
        assertTrue(errors.isEmpty())
    }

    @Test
    fun matcherErrorsMapToInputIndex() {
        assertEquals(0, matcherErrorItemIndex(RuleEditorMatcherError.PATTERN_INVALID))
        assertEquals(0, matcherErrorItemIndex(RuleEditorMatcherError.MINIMUM_INVALID))
        assertEquals(0, matcherErrorItemIndex(RuleEditorMatcherError.RANGE_INVALID))
        assertEquals(1, matcherErrorItemIndex(RuleEditorMatcherError.MAXIMUM_INVALID))
        assertEquals(2, matcherErrorItemIndex(RuleEditorMatcherError.INCLUDE_INVALID))
        assertEquals(3, matcherErrorItemIndex(RuleEditorMatcherError.EXCLUDE_INVALID))
    }

    @Test
    fun snapshotConfigRequiresAppAndSelector() {
        val errors = validateSnapshotConfig(SnapshotConfigDraft(appId = "", selector = ""))
        assertEquals(
            setOf(SnapshotConfigError.APP_REQUIRED, SnapshotConfigError.SELECTOR_REQUIRED),
            errors.keys,
        )
    }

    @Test
    fun snapshotConfigRejectsInvalidSelector() {
        val errors = validateSnapshotConfig(SnapshotConfigDraft(appId = "tv.danmaku.bili", selector = "["))
        assertEquals(setOf(SnapshotConfigError.SELECTOR_INVALID), errors.keys)
    }

    @Test
    fun snapshotConfigAcceptsValidDraft() {
        val errors = validateSnapshotConfig(
            SnapshotConfigDraft(appId = "tv.danmaku.bili", selector = "[text=\"更新\"]"),
        )
        assertTrue(errors.isEmpty())
    }
}
