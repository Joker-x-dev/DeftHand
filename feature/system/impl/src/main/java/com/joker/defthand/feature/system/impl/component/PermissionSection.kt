package com.joker.defthand.feature.system.impl.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory

/**
 * 权限列表分组，标题与卡片共用列表键和位移动画。
 *
 * @param key 分组稳定标识
 * @param titleResId 标题资源
 * @param endWidget 整组操作或说明入口
 * @param content 分组卡片
 */
internal fun LazyListScope.permissionSection(
    key: String,
    @StringRes titleResId: Int,
    endWidget: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    animatedPageItem(key) {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
            AppPreferenceCategory(title = stringResource(titleResId), endWidget = endWidget)
            content()
        }
    }
}
