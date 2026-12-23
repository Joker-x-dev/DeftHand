package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedListItem
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppButtonPreference
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.demo.api.R.string as Label
import com.joker.defthand.feature.demo.impl.viewmodel.ListGuideAction
import com.joker.defthand.feature.demo.impl.viewmodel.ListTaskPhase

/**
 * 异步状态、步骤、警告和长文本示例。
 * @param task 单次任务阶段
 * @param group 整组任务阶段
 * @param onAction 演示事件
 */
internal fun LazyListScope.guidanceRows(task: ListTaskPhase, group: ListTaskPhase, onAction: (ListGuideAction) -> Unit) {
    animatedPageItem("inline-card") { InlineActionCard(task, onAction) }
    animatedPageItem("group-async") { GroupAsyncExample(group) { onAction(ListGuideAction.RunGroup) } }
    guideListSection("steps", Label.api_list_steps) {
        guideStepRow("step-one", 1, Label.api_list_first, Label.api_list_first_hint)
        guideStepRow("step-two", 2, Label.api_list_second, Label.api_list_second_hint)
    }
    animatedPageItem("warning-example") {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
            GuideWarningCard(
                title = stringResource(Label.api_list_warning),
                summary = stringResource(Label.api_list_warning_hint),
                tag = stringResource(Label.api_list_risk),
            )
        }
    }
    longTextExample()
}

/**
 * 整组任务的按钮始终保留，主行只负责显示状态。
 * @param phase 整组任务阶段
 * @param onRun 首次执行或再次执行
 */
@Composable
private fun GroupAsyncExample(phase: ListTaskPhase, onRun: () -> Unit) {
    val running = phase == ListTaskPhase.Running
    AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
        AppPreferenceCategory(title = stringResource(Label.list_guide_group_async)) {
            AppCategoryTextButton(
                text = stringResource(
                    when (phase) {
                        ListTaskPhase.Running -> Label.list_guide_group_async_running_action
                        ListTaskPhase.Completed -> Label.list_guide_group_async_action
                        else -> Label.api_list_start
                    },
                ),
                color = if (running) AppColors.disabledOnSurface else AppColors.primary,
            ) {
                if (!running) onRun()
            }
        }
        AppCard {
            AppListGroup {
                item(key = "task") {
                    AppStatusSwitchingPreference(
                        title = stringResource(Label.list_guide_group_async_task),
                        summary = when (phase) {
                            ListTaskPhase.Idle -> stringResource(Label.list_guide_group_async_hint)
                            ListTaskPhase.Completed -> stringResource(Label.list_guide_group_async_done)
                            else -> null
                        },
                        status = stringResource(
                            if (phase == ListTaskPhase.Completed) Label.api_list_done else Label.list_guide_group_idle,
                        ),
                        switching = running,
                    )
                }
            }
        }
    }
}

/** 普通分组标题与可选择的长文本。 */
private fun LazyListScope.longTextExample() {
    animatedPageItem("long-example") {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
            AppPreferenceCategory(title = stringResource(Label.api_list_text_title))
            GuideTextCard(text = stringResource(Label.api_list_text))
        }
    }
}

/**
 * 单次异步任务和独立取消入口。
 * @param phase 当前任务阶段
 * @param onAction 演示事件
 */
@Composable
private fun InlineActionCard(phase: ListTaskPhase, onAction: (ListGuideAction) -> Unit = {}) {
    val running = phase == ListTaskPhase.Running
    AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
        AppPreferenceCategory(title = stringResource(Label.api_list_inline)) {
            AppCategoryTextButton(stringResource(Label.guide_reset)) { onAction(ListGuideAction.Reset) }
        }
        AppCard {
            AppListGroup {
                item(key = "task") {
                    AppStatusSwitchingPreference(
                        title = stringResource(Label.api_list_task),
                        summary = stringResource(
                            when (phase) {
                                ListTaskPhase.Idle -> Label.api_list_task_hint
                                ListTaskPhase.Running -> Label.api_list_running
                                ListTaskPhase.Failed -> Label.api_list_failure
                                ListTaskPhase.Completed -> Label.api_list_done_hint
                            },
                        ),
                        status = stringResource(
                            when (phase) {
                                ListTaskPhase.Failed -> Label.api_list_retry
                                ListTaskPhase.Completed -> Label.api_list_done
                                else -> Label.api_list_start
                            },
                        ),
                        switching = running,
                        onClick = if (running || phase == ListTaskPhase.Completed) null else ({ onAction(ListGuideAction.Start) }),
                    )
                }
                animatedListItem("cancel", expanded = running) {
                    AppBasicComponent(
                        title = stringResource(Label.api_list_cancel),
                        enabled = running,
                        onClick = { if (phase == ListTaskPhase.Running) onAction(ListGuideAction.Cancel) },
                    )
                }
                animatedListItem("simulate", expanded = running) {
                    // 正文仅作说明，右侧按钮是唯一点击目标。
                    AppButtonPreference(
                        title = stringResource(Label.api_list_test),
                        buttonText = stringResource(Label.api_list_fail),
                        onButtonClick = { if (phase == ListTaskPhase.Running) onAction(ListGuideAction.Fail) },
                    )
                }
            }
        }
    }
}

/** 单次任务各阶段、整组任务和长文本的明暗主题对照。 */
@ComponentPreviewLightAndDark
@Preview(name = "中文", locale = "zh-rCN", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
private fun InlineActionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            animatedPageItem("running") { InlineActionCard(ListTaskPhase.Running) }
            animatedPageItem("failed") { InlineActionCard(ListTaskPhase.Failed) }
            animatedPageItem("completed") { InlineActionCard(ListTaskPhase.Completed) }
            animatedPageItem("group") { GroupAsyncExample(ListTaskPhase.Idle) {} }
            longTextExample()
        }
    }
}
