package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.feature.demo.api.model.DemoItem
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.CenterColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.demo.impl.viewmodel.DatabaseViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 数据库示例路由
 *
 * @param viewModel Hilt 注入的 DatabaseViewModel
 * @author Joker.X
 */
@Composable
fun DatabaseRoute(
    viewModel: DatabaseViewModel = hiltViewModel()
) {
    // 收集数据库列表状态
    val items by viewModel.items.collectAsState()
    // 收集标题输入状态
    val title by viewModel.title.collectAsState()
    // 收集描述输入状态
    val description by viewModel.description.collectAsState()

    DatabaseScreen(
        title = title,
        description = description,
        items = items,
        onTitleChange = viewModel::onTitleChange,
        onDescriptionChange = viewModel::onDescriptionChange,
        onAddClick = viewModel::addItem,
        onDeleteItem = viewModel::deleteItem,
        onClearAll = viewModel::clearAll
    )
}

/**
 * 数据库示例界面
 *
 * @param title 标题输入框内容
 * @param description 描述输入框内容
 * @param items Demo 表数据
 * @param onTitleChange 标题输入变化回调
 * @param onDescriptionChange 描述输入变化回调
 * @param onAddClick 点击新增记录
 * @param onDeleteItem 删除指定记录
 * @param onClearAll 清空所有记录
 * @author Joker.X
 */
@Composable
fun DatabaseScreen(
    title: String = "",
    description: String = "",
    items: List<DemoItem> = emptyList(),
    onTitleChange: (String) -> Unit = {},
    onDescriptionChange: (String) -> Unit = {},
    onAddClick: () -> Unit = {},
    onDeleteItem: (Long) -> Unit = {},
    onClearAll: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(DemoRes.string.database_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        DatabaseContent(
            contentPadding = paddingValues,
            title = title,
            description = description,
            items = items,
            onTitleChange = onTitleChange,
            onDescriptionChange = onDescriptionChange,
            onAddClick = onAddClick,
            onDeleteItem = onDeleteItem,
            onClearAll = onClearAll
        )
    }
}

/**
 * 数据库页面内容
 *
 * @param contentPadding 页面脚手架提供的系统栏和顶部栏边距
 * @param title 标题输入
 * @param description 描述输入
 * @param items Demo 列表数据
 * @param onTitleChange 标题更新回调
 * @param onDescriptionChange 描述更新回调
 * @param onAddClick 新增记录回调
 * @param onDeleteItem 删除记录回调
 * @param onClearAll 清空列表回调
 * @author Joker.X
 */
@Composable
private fun DatabaseContent(
    contentPadding: PaddingValues,
    title: String,
    description: String,
    items: List<DemoItem>,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onAddClick: () -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit
) {
    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        // 标题与表单分成两个懒加载条目，页面首组标题不叠加顶部区块间距。
        item(key = "database-crud-title") {
            SectionHeading(
                titleResId = DemoRes.string.database_crud_title,
                topSpacing = 0.dp,
            )
        }
        item(key = "database-crud-description") {
            AppText(
                text = stringResource(DemoRes.string.database_crud_description),
                color = AppColors.onSurfaceContainerVariant,
                level = AppTextLevel.SECONDARY,
                modifier = Modifier.padding(horizontal = SpacePaddingLarge),
            )
        }
        // 标题为单行卡片式输入，卡片绘制与标题行由 COUI 负责。
        item(key = "database-title-input") {
            AppInputView(
                value = title,
                onValueChange = onTitleChange,
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(DemoRes.string.database_title_required),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
        }
        // 描述为多行卡片式输入，允许换行输入较长文案。
        item(key = "database-description-input") {
            AppInputView(
                value = description,
                onValueChange = onDescriptionChange,
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(DemoRes.string.database_description_optional),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                singleLine = false,
            )
        }
        item(key = "database-actions") {
            AppRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppTextButton(text = stringResource(DemoRes.string.database_clear_all), onClick = onClearAll, enabled = items.isNotEmpty(), tone = AppTextButtonTone.FILLED)
                AppButton(text = stringResource(DemoRes.string.database_add),
                    onClick = onAddClick,
                    enabled = title.isNotBlank(),
                    style = AppButtonStyle.OUTLINED
                )
            }
        }
        item(key = "database-list-title") {
            SectionHeading(
                titleText = stringResource(DemoRes.string.database_count_format, items.size),
            )
        }
        if (items.isEmpty()) {
            item(key = "database-empty") {
                EmptyDatabaseCard()
            }
        } else {
            items(items, key = { it.id }) { item ->
                DemoListItem(
                    item = item,
                    onDeleteItem = onDeleteItem,
                )
            }
        }
    }
}

/** 空数据库状态卡片。 */
@Composable
private fun EmptyDatabaseCard() {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        CenterColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpacePaddingLarge),
        ) {
            AppText(
                text = stringResource(DemoRes.string.database_empty),
                color = AppColors.onSurfaceSecondary,
            )
        }
    }
}

/**
 * 单条 Demo 展示
 *
 * @param item Demo 实体
 * @param onDeleteItem 删除该条记录回调
 * @author Joker.X
 */
@Composable
private fun DemoListItem(
    item: DemoItem,
    onDeleteItem: (Long) -> Unit
) {
    // 数据记录更新时间展示文案
    val formattedTime = remember(item.updatedAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(item.updatedAt))
    }

    val desc = item.description.ifBlank { stringResource(DemoRes.string.database_no_description) }
    // 左侧只展示记录信息，删除是右侧独立操作，使用带分隔线的操作项区分两块命中区域。
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            item(key = item.id) {
                AppActionWithDividerPreference(
                    title = item.title.ifBlank { stringResource(DemoRes.string.database_unnamed_record) },
                    summary = stringResource(DemoRes.string.database_updated_format, desc, formattedTime),
                    trailing = {
                        AppTextButton(
                            text = stringResource(DemoRes.string.database_delete),
                            onClick = { onDeleteItem(item.id) },
                            tone = AppTextButtonTone.FILLED,
                        )
                    },
                )
            }
        }
    }
}

/**
 * 数据库界面浅色主题预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun DatabasePreview() {
    AppTheme {
        DatabaseScreen(
            title = "标题",
            description = "描述",
            items = previewDemoItems()
        )
    }
}

/**
 * 数据库界面深色主题预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun DatabasePreviewDark() {
    AppTheme(darkTheme = true) {
        DatabaseScreen(
            title = "标题",
            description = "描述",
            items = previewDemoItems()
        )
    }
}

/**
 * 预览用 Demo 数据
 *
 * @return 示例数据列表
 * @author Joker.X
 */
private fun previewDemoItems() = listOf(
    DemoItem(id = 1, title = "演示标题 A", description = "这是第一条记录", updatedAt = 1_700_000_000_000L),
    DemoItem(id = 2, title = "演示标题 B", description = "描述可以留空", updatedAt = 1_700_000_000_000L),
    DemoItem(id = 3, title = "演示标题 C", description = "点击右侧图标删除", updatedAt = 1_700_000_000_000L)
)
