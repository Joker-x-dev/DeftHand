package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import androidx.compose.foundation.layout.padding
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.ui.component.search.AppSearchBar
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 应用选择器条目。
 *
 * @param appId 应用包名
 * @param name 应用名称
 * @param used 该应用是否已在当前订阅中，用于避免重复添加
 * @author Joker.X
 */
data class AppPickerRow(
    val appId: String,
    val name: String,
    val used: Boolean,
)

/**
 * 构造应用选择候选行。
 *
 * 过滤与「是否已在订阅中」的判定集中在这里，调用方只负责提供已安装应用、搜索词与已占用包名集合。
 *
 * @param installed 已安装应用
 * @param query 搜索词，按应用名或包名匹配
 * @param usedAppIds 已被订阅占用的包名集合
 * @return 候选行列表
 * @author Joker.X
 */
fun buildAppPickerRows(
    installed: List<InstalledAppRow>,
    query: String,
    usedAppIds: Set<String>,
): List<AppPickerRow> {
    val keyword = query.trim()
    return installed
        .filter { row ->
            keyword.isEmpty() ||
                row.name.contains(keyword, ignoreCase = true) ||
                row.appId.contains(keyword, ignoreCase = true)
        }
        .map { row -> AppPickerRow(appId = row.appId, name = row.name, used = row.appId in usedAppIds) }
}

/**
 * 应用选择弹层。
 *
 * 订阅里的应用规则组、全局规则组的应用例外都需要按包名挑选应用，共用一个选择弹层；
 * 弹层交给项目统一的浮层宿主渲染，搜索词是弹层内部状态，选中或改为手动输入后立即关闭。
 *
 * @author Joker.X
 */
object RuleEditorAppPickerSheet {

    /**
     * 展示应用选择弹层。
     *
     * @param installed 已安装应用
     * @param usedAppIds 已在订阅中的包名集合
     * @param onPick 选中应用回调，参数为包名
     * @param onManualInput 手动输入包名回调
     * @author Joker.X
     */
    fun show(
        installed: List<InstalledAppRow>,
        usedAppIds: Set<String>,
        onPick: (String) -> Unit,
        onManualInput: () -> Unit,
    ) {
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_app_pick),
            options = AppSheetOptions(
                outsideMargin = RuleEditorSheetMargins,
                insideMargin = RuleEditorSheetMargins,
                // 标题栏左侧为关闭，与「添加云端模型」弹层一致；选择后立即写入，不需要确认动作
                startAction = {
                    AppIconButton(
                        onClick = { AppBottomSheetState.hide() },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = AppBottomSheetState.resolveString(CoreRes.string.rule_editor_cancel),
                        )
                    }
                },
            ),
            content = {
                RuleEditorAppPickerSheetContent(
                    installed = installed,
                    usedAppIds = usedAppIds,
                    onPick = { appId ->
                        onPick(appId)
                        AppBottomSheetState.hide()
                    },
                    onManualInput = {
                        // 先关闭弹层再弹输入对话框，避免两层弹层叠在一起
                        AppBottomSheetState.hide()
                        onManualInput()
                    },
                )
            },
        )
    }
}

/**
 * 应用选择弹层内容。
 *
 * @param installed 已安装应用
 * @param usedAppIds 已在订阅中的包名集合
 * @param onPick 选中应用回调
 * @param onManualInput 手动输入包名回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorAppPickerSheetContent(
    installed: List<InstalledAppRow>,
    usedAppIds: Set<String>,
    onPick: (String) -> Unit,
    onManualInput: () -> Unit,
) {
    // 搜索词是弹层内部状态：关闭后再打开应当回到完整列表
    var query by remember { mutableStateOf("") }
    val rows = remember(installed, query, usedAppIds) {
        buildAppPickerRows(installed = installed, query = query, usedAppIds = usedAppIds)
    }
    RuleEditorSheetContent {
        item {
            // 复用项目统一的搜索栏：应用列表页用的就是它，避免同一屏出现两种搜索框
            AppSearchBar(
                query = query,
                onQueryChange = { value -> query = value },
                searchHintResId = RuleRes.string.rule_editor_app_search_hint,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (rows.isEmpty()) {
            item {
                AppText(
                    text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_app_pick_empty),
                    level = AppTextLevel.SECONDARY,
                    color = AppColors.onSurfaceContainerVariant,
                )
            }
        }
        items(rows) { row ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    title = row.name.ifBlank { row.appId },
                    summary = row.appId,
                    startAction = {
                        AppIcon(
                            name = row.name,
                            icon = rememberAppIconByPackage(row.appId),
                        )
                    },
                    endActions = {
                        if (row.used) {
                            AppText(
                                text = AppBottomSheetState.resolveString(
                                    RuleRes.string.rule_editor_app_already_used,
                                ),
                                level = AppTextLevel.LABEL,
                                color = AppColors.onSurfaceContainerVariant,
                            )
                        }
                    },
                    enabled = !row.used,
                    onClick = { onPick(row.appId) },
                )
            }
        }
        item {
            // 手动输入兜底：包名不在已安装列表里时仍然可以添加
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppArrowPreference(
                    title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_app_manual),
                    onClick = onManualInput,
                )
            }
        }
    }
}

/**
 * 应用选择弹层浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorAppPickerSheetPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            RuleEditorAppPickerSheetContent(
                installed = listOf(
                    InstalledAppRow(appId = "tv.danmaku.bili", name = "哔哩哔哩"),
                    InstalledAppRow(appId = "com.baidu.input", name = "百度输入法"),
                ),
                usedAppIds = setOf("com.baidu.input"),
                onPick = {},
                onManualInput = {},
            )
        }
    }
}
