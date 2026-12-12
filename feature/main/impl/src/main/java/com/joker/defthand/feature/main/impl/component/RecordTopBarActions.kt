package com.joker.defthand.feature.main.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.main.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.core.ui.component.button.CircleIconButton
import com.joker.defthand.feature.main.api.R as MainRes

/**
 * 录制模式的顶栏右侧动作。
 *
 * 录制模式只有市场入口，没有设置按钮；市场属于无参数跳转，直接调用模块 Navigator。
 *
 * @author Joker.X
 */
@Composable
fun RecordTopBarActions() {
    CircleIconButton(
        painter = painterResource(MainRes.drawable.ic_tabler_building_store),
        contentDescription = stringResource(MainRes.string.workspace_sidebar_record_market),
        onClick = { MarketNavigator.toHome(tab = MarketMode.RECORD.value) },
    )
}

/**
 * 录制模式顶栏动作浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RecordTopBarActionsPreview() {
    AppTheme {
        RecordTopBarActions()
    }
}
