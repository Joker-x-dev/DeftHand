package com.joker.defthand.feature.main.impl.component

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.main.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.feature.rule.api.file.SubscriptionMimeTypes
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.core.ui.component.button.CircleIconButton
import com.joker.defthand.feature.rule.api.state.RuleSubscriptionState
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes
import com.joker.defthand.feature.main.api.R as MainRes

/**
 * 规则模式的顶栏右侧动作。
 *
 * 左侧「＋」聚合新建、导入与从市场下载三个入口，菜单自按钮下方展开；右侧进入规则设置。
 *
 * 顶栏由首页统一渲染，因此这里不持有规则页面的 ViewModel：新建直接走模块 Navigator，
 * 导入交给进程级订阅状态处理。
 *
 * @author Joker.X
 */
@Composable
fun RuleTopBarActions() {
    // 新增菜单的展开态，只影响本次弹出的锚点。
    var menuExpanded by remember { mutableStateOf(false) }
    // 文件选择器：选中后把文件地址交给订阅状态解析入库。
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        RuleSubscriptionState.importFromUri(uri)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
        Box {
            CircleIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                contentDescription = stringResource(CoreRes.string.rule_subs_action_add),
                onClick = { menuExpanded = !menuExpanded },
            )
            AppListPopup(
                show = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                alignment = AppPopupAlignment.END,
                groups = listOf(
                    AppDropdownGroup(
                        items = listOf(
                            AppDropdownItem(
                                text = stringResource(CoreRes.string.rule_subs_action_create),
                                icon = { iconModifier ->
                                    CommonIcon(
                                        painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                                        contentDescription = null,
                                        modifier = iconModifier,
                                        size = null,
                                        tint = AppColors.onSurfaceVariantSummary,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    RuleNavigator.toRuleEditor()
                                },
                            ),
                            AppDropdownItem(
                                text = stringResource(CoreRes.string.rule_subs_action_import),
                                icon = { iconModifier ->
                                    CommonIcon(
                                        painter = painterResource(CoreRes.drawable.ic_tabler_cloud_upload),
                                        contentDescription = null,
                                        modifier = iconModifier,
                                        size = null,
                                        tint = AppColors.onSurfaceVariantSummary,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    importLauncher.launch(SubscriptionMimeTypes)
                                },
                            ),
                            AppDropdownItem(
                                text = stringResource(RuleRes.string.rule_subs_action_download),
                                icon = { iconModifier ->
                                    CommonIcon(
                                        painter = painterResource(CoreRes.drawable.ic_tabler_download),
                                        contentDescription = null,
                                        modifier = iconModifier,
                                        size = null,
                                        tint = AppColors.onSurfaceVariantSummary,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    MarketNavigator.toHome(tab = MarketMode.RULE.value)
                                },
                            ),
                        ),
                    ),
                ),
            )
        }
        CircleIconButton(
            painter = painterResource(MainRes.drawable.ic_tabler_settings),
            contentDescription = stringResource(CoreRes.string.rule_settings_title),
            onClick = { RuleNavigator.toRuleSettings() },
        )
    }
}

/**
 * 规则模式顶栏动作浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleTopBarActionsPreview() {
    AppTheme {
        RuleTopBarActions()
    }
}
