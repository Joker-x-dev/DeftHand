package com.joker.defthand.feature.system.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.system.impl.viewmodel.PrivilegeAdbViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 电脑 ADB 子标签路由入口。
 *
 * @param contentPadding 页面安全区边距
 * @param viewModel 电脑 ADB 子标签 ViewModel
 * @author Joker.X
 */
@Composable
fun PrivilegeAdbTabRoute(
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: PrivilegeAdbViewModel = hiltViewModel(),
) {
    PrivilegeAdbTabScreen(
        contentPadding = contentPadding,
        adbCommand = viewModel.adbCommand,
        onCopyAdbCommand = viewModel::onCopyAdbCommand,
    )
}

/**
 * 电脑 ADB 子标签界面。
 *
 * 展示一次性启动命令，用户在电脑执行后即可拉起特权服务。
 *
 * @param contentPadding 页面安全区边距
 * @param adbCommand 电脑 ADB 启动命令
 * @param onCopyAdbCommand 复制命令回调
 * @author Joker.X
 */
@Composable
fun PrivilegeAdbTabScreen(
    contentPadding: PaddingValues = PaddingValues(),
    adbCommand: String = "",
    onCopyAdbCommand: () -> Unit = {},
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "privilege-adb-steps-title") {
            SectionHeading(titleResId = CoreRes.string.privilege_section_steps, topSpacing = 0.dp)
        }
        item(key = "privilege-adb-steps") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "privilege-adb-connect-step") {
                        AppBasicComponent(
                            title = "1  ${stringResource(SystemRes.string.privilege_adb_step_connect_title)}",
                            summary = stringResource(SystemRes.string.privilege_adb_step_connect_summary),
                        )
                    }
                    item(key = "privilege-adb-run-step") {
                        AppBasicComponent(
                            title = "2  ${stringResource(SystemRes.string.privilege_adb_step_run_title)}",
                            summary = stringResource(SystemRes.string.privilege_adb_step_run_summary),
                        )
                    }
                }
            }
        }
        item(key = "privilege-adb-command-title") {
            SectionHeading(titleResId = SystemRes.string.privilege_adb_command)
        }
        item(key = "privilege-adb-command") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppText(
                    text = adbCommand,
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacePaddingLarge, vertical = SpacePaddingMedium),
                )
            }
        }
        item(key = "privilege-adb-actions") {
            AppButton(text = stringResource(SystemRes.string.privilege_adb_action_copy),
                modifier = Modifier.fillMaxWidth(),
                onClick = onCopyAdbCommand
            )
        }
    }
}

/**
 * 电脑 ADB 子标签浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun PrivilegeAdbTabPreview() {
    AppTheme {
        PrivilegeAdbTabScreen(adbCommand = "adb shell /data/app/.../libprivkitstarter.so")
    }
}

/**
 * 电脑 ADB 子标签深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun PrivilegeAdbTabPreviewDark() {
    AppTheme(darkTheme = true) {
        PrivilegeAdbTabScreen(adbCommand = "adb shell /data/app/.../libprivkitstarter.so")
    }
}
