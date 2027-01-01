package com.joker.defthand.feature.system.impl.view

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppButtonPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.system.api.R as SystemRes
import com.joker.defthand.feature.system.impl.R as ImplRes

/**
 * 电脑 ADB 操作和可展开的完整命令。
 * @param adbCommand 当前安装包对应的启动命令
 * @param onCopy 复制原始命令
 */
@Composable
internal fun PrivilegeAdbGroup(adbCommand: String, onCopy: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            item(key = "command") {
                // 正文切换命令可见性，复制始终使用原始命令。
                AppButtonPreference(
                    title = stringResource(
                        if (expanded) ImplRes.string.impl_privilege_hide_command else ImplRes.string.impl_privilege_show_command,
                    ),
                    summary = stringResource(SystemRes.string.privilege_adb_step_run_summary),
                    onClick = { expanded = !expanded },
                    buttonText = stringResource(SystemRes.string.privilege_adb_action_copy),
                    onButtonClick = onCopy,
                )
                AppExpandableGroupContent(expanded) {
                    AppBasicComponent {
                        SelectionContainer {
                            AppText(text = adbCommand, level = AppTextLevel.SECONDARY)
                        }
                    }
                }
            }
        }
    }
}
