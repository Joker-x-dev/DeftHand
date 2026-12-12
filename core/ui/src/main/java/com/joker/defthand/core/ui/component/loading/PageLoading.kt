package com.joker.defthand.core.ui.component.loading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.basic.InfiniteProgressIndicator

/**
 * 页面加载中
 *
 * @param modifier 可选修饰符
 * @author Joker.X
 */
@Composable
fun PageLoading(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        InfiniteProgressIndicator()
        SpaceVerticalSmall()
        AppText(text = stringResource(R.string.loading), level = AppTextLevel.SECONDARY)
    }
}

/**
 * 页面加载状态预览
 */
@Preview(showBackground = true)
@Composable
fun PageLoadingPreview() {
    AppTheme {
        PageLoading()
    }
}
