package com.joker.defthand.feature.record.api.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.preview.previewCategories
import com.joker.defthand.feature.record.api.state.RecordMacroState
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.record.api.R as RecordRes

/**
 * 分类管理弹层的对话状态。
 *
 * 弹层内容由全局宿主持有，输入与确认对话框都挂在这份状态上：
 * 行内按钮与标题栏动作写入目标，对话框读取目标并回写结果。
 *
 * @author Joker.X
 */
private class RecordCategoryManageForm {
    /** 新建分类对话框是否展开。 */
    var creating by mutableStateOf(false)

    /** 新建分类的名称草稿。 */
    var createDraft by mutableStateOf("")

    /** 待重命名的分类，为空时不展开重命名对话框。 */
    var renaming by mutableStateOf<RecordCategory?>(null)

    /** 重命名输入草稿。 */
    var renameDraft by mutableStateOf("")

    /** 待删除确认的分类，为空时不展开删除确认对话框。 */
    var deleting by mutableStateOf<RecordCategory?>(null)
}

/**
 * 录制分类管理弹层。
 *
 * 弹层承担分类的增删改查：标题栏右侧依次是关闭与新建动作，「＋」打开名称输入对话框；
 * 已有分类按列表分组展示，每行的右侧是独立的编辑与删除圆形图标按钮，左侧只展示名称、不响应点击。
 * 标题栏动作只驱动弹层内操作，操作结果即时生效，没有额外的保存按钮。
 *
 * @author Joker.X
 */
object RecordCategoryManageSheet {

    /**
     * 展示分类管理弹层。
     *
     * @param onAddCategory 新建分类回调，接收新分类名称
     * @param onRenameCategory 重命名分类回调，接收分类标识与新名称
     * @param onDeleteCategory 删除分类回调
     * @author Joker.X
     */
    fun show(
        onAddCategory: (String) -> Unit,
        onRenameCategory: (String, String) -> Unit,
        onDeleteCategory: (String) -> Unit,
    ) {
        val form = RecordCategoryManageForm()
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(RecordRes.string.record_category_manage),
            options = AppSheetOptions(
                // 内容自带左右边距，弹层外框不再叠加留白；面板底色交给统一材质，这里不传颜色。
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
                startAction = {
                    AppIconButton(
                        onClick = { AppBottomSheetState.hide() },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = AppBottomSheetState.resolveString(RecordRes.string.record_action_cancel),
                        )
                    }
                },
                endAction = {
                    // 右侧两个动作：左关闭、右新建，按钮间距与标题栏内边距保持一致。
                    AppRow(
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                        fillMaxWidth = false,
                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                    ) {
                        // 新建在左、关闭在右：与用户约定的标题栏顺序一致。
                        AppIconButton(
                            onClick = {
                                form.createDraft = ""
                                form.creating = true
                            },
                        ) {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                                contentDescription = AppBottomSheetState.resolveString(RecordRes.string.record_category_create),
                            )
                        }
                        AppIconButton(onClick = { AppBottomSheetState.hide() }) {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_check),
                                contentDescription = AppBottomSheetState.resolveString(RecordRes.string.record_action_confirm),
                            )
                        }
                    }
                },
            ),
            content = {
                // 弹层内容独立于页面组合，只有可观察的分类状态才能跟随新建、重命名与删除即时刷新。
                val categories by RecordMacroState.categoriesFlow.collectAsState()
                RecordCategoryManageContent(
                    categories = categories,
                    form = form,
                    onAddCategory = onAddCategory,
                    onRenameCategory = onRenameCategory,
                    onDeleteCategory = onDeleteCategory,
                )
            },
        )
    }
}

/**
 * 分类管理弹层内容。
 *
 * @param categories 用户自建分类列表，不含内置「全部」
 * @param form 弹层对话状态
 * @param onAddCategory 新建分类回调
 * @param onRenameCategory 重命名分类回调
 * @param onDeleteCategory 删除分类回调
 * @author Joker.X
 */
@Composable
private fun RecordCategoryManageContent(
    categories: List<RecordCategory>,
    form: RecordCategoryManageForm,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
) {
    val settings = LocalAppSettings.current
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (settings.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    if (categories.isEmpty()) {
                        // 空分组补一行占位，避免弹层只剩标题栏。
                        item(key = "category-empty") {
                            AppBasicComponent(title = stringResource(RecordRes.string.record_category_empty))
                        }
                    } else {
                        categories.forEach { category ->
                            item(key = category.id) {
                                // 该行不可点击，不需要竖分隔线；右侧编辑与删除是独立操作。
                                AppBasicComponent(
                                    title = category.name,
                                    endActions = {
                                        // 白色卡片内的动作统一用圆形按钮，与规则、订阅管理保持一致。
                                        AppRow(
                                            fillMaxWidth = false,
                                            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                                        ) {
                                            CardActionButton(
                                                icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                                                contentDescription = stringResource(RecordRes.string.record_category_edit),
                                                onClick = {
                                                    form.renameDraft = category.name
                                                    form.renaming = category
                                                },
                                            )
                                            CardActionButton(
                                                icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                                contentDescription = stringResource(RecordRes.string.record_action_delete),
                                                onClick = { form.deleting = category },
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 新建分类：输入对话框，名称非空才允许确认。
    AppInputDialog(
        show = form.creating,
        value = form.createDraft,
        onValueChange = { form.createDraft = it },
        onDismissRequest = { form.creating = false },
        title = stringResource(RecordRes.string.record_category_create),
        confirmEnabled = form.createDraft.isNotBlank(),
        onConfirm = { value ->
            onAddCategory(value.trim())
            form.creating = false
        },
        onCancel = { form.creating = false },
    )

    // 退场动画期间重命名目标可能已置空，先记录目标再交给确认回调。
    val renameTarget = form.renaming
    AppInputDialog(
        show = renameTarget != null,
        value = form.renameDraft,
        onValueChange = { form.renameDraft = it },
        onDismissRequest = { form.renaming = null },
        title = renameTarget?.let { target ->
            stringResource(RecordRes.string.record_category_rename, target.name)
        },
        confirmEnabled = form.renameDraft.isNotBlank(),
        onConfirm = { value ->
            renameTarget?.let { target -> onRenameCategory(target.id, value.trim()) }
            form.renaming = null
        },
        onCancel = { form.renaming = null },
    )

    // 退场动画期间删除目标可能已置空，先记录目标再交给确认回调。
    val deleteTarget = form.deleting
    AppConfirmDialog(
        show = deleteTarget != null,
        title = stringResource(RecordRes.string.record_category_delete_title),
        summary = deleteTarget?.let { target ->
            stringResource(RecordRes.string.record_category_delete_summary, target.name)
        },
        confirmText = stringResource(RecordRes.string.record_action_delete),
        cancelText = stringResource(RecordRes.string.record_action_cancel),
        destructive = true,
        onDismissRequest = { form.deleting = null },
        onConfirm = {
            deleteTarget?.let { target -> onDeleteCategory(target.id) }
            form.deleting = null
        },
        onCancel = { form.deleting = null },
        options = AppDialogOptions(largeScreen = false),
    )
}

/**
 * 分类管理弹层内容浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RecordCategoryManageContentPreview() {
    AppTheme {
        RecordCategoryManageContent(
            categories = previewCategories,
            form = RecordCategoryManageForm(),
            onAddCategory = {},
            onRenameCategory = { _, _ -> },
            onDeleteCategory = {},
        )
    }
}
