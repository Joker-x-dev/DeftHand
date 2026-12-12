package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.impl.component.AiComposerStatesShowcase
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 输入区形态示例路由。
 *
 * 页面只做静态陈列，不注入 ViewModel，也不发起网络请求。
 *
 * @author Joker.X
 */
@Composable
fun ComposerStatesRoute() {
    ComposerStatesScreen()
}

/**
 * 输入区形态示例界面。
 *
 * @author Joker.X
 */
@Composable
fun ComposerStatesScreen() {
    AppScaffold(
        titleText = stringResource(DemoRes.string.composer_states_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        ComposerStatesContent(contentPadding = paddingValues)
    }
}

/**
 * 输入区形态示例内容：纵向滚动列出输入区全部形态。
 *
 * 输入胶囊自带左右留白，页面不再追加左右内边距。
 *
 * @param contentPadding 页面 Scaffold 提供的内容边距
 * @author Joker.X
 */
@Composable
private fun ComposerStatesContent(contentPadding: PaddingValues) {
    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalPadding = 0.dp,
    ) {
        item {
            AiComposerStatesShowcase()
        }
    }
}

/** 输入区形态示例浅色预览。 */
@ScreenPreview
@Composable
private fun ComposerStatesPreview() {
    AppTheme { ComposerStatesScreen() }
}

/** 输入区形态示例深色预览。 */
@ScreenPreviewDark
@Composable
private fun ComposerStatesPreviewDark() {
    AppTheme(darkTheme = true) { ComposerStatesScreen() }
}
