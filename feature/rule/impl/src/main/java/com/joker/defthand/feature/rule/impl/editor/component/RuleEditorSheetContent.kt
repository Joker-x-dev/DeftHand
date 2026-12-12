package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/**
 * 编辑模式弹层的标准外框留白。
 *
 * 与「添加云端模型」等既有弹层一致：内容自带左右边距，弹层本身不再叠加外框留白，
 * 否则表单字段会比其它弹层多出一圈缩进。
 *
 * @author Joker.X
 */
val RuleEditorSheetMargins = DpSize.Zero

/**
 * 编辑模式弹层内容列表。
 *
 * 统一承载弹层内容的滚动、左右边距、条目间距与底部安全区，避免每个弹层各写一套造成视觉不一致；
 * 弹层为独立窗口，底部按系统导航条高度预留，末项不被手势条遮挡。
 *
 * @param content 弹层内容
 * @author Joker.X
 */
@Composable
fun RuleEditorSheetContent(content: LazyListScope.() -> Unit) {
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
        content = content,
    )
}
