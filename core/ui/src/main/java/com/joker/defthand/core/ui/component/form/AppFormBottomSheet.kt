package com.joker.defthand.core.ui.component.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.core.base.form.FormValidator
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/**
 * 创建独立的子表单会话。只有确认通过才回填，关闭弹层不会修改父草稿。
 * @param title 弹层标题
 * @param initial 不可变的编辑初值
 * @param validator 子表单校验
 * @param onConfirm 同步回填父草稿，最终持久化由父表单负责
 * @param errorIndex 首个错误字段对应的正文条目下标
 * @param scrollFeedback 是否启用越界回弹与跟随全局设置的滚动触感
 * @param onDismissRequest 关闭弹层回调，用于外部维护弹层开关状态
 * @param content 正文接收草稿、字段错误和更新回调
 */
fun <T, K : Any, E> showAppFormBottomSheet(
    title: String,
    initial: T,
    validator: FormValidator<T, K, E>,
    onConfirm: (T) -> Unit,
    errorIndex: (K) -> Int = { 0 },
    scrollFeedback: Boolean = false,
    onDismissRequest: (() -> Unit)? = null,
    content: LazyListScope.(T, Map<K, E>, (T) -> Unit) -> Unit,
) {
    // 标题操作和正文由不同的组合位置渲染，共享同一次打开创建的控制器。
    val form = FormController(initial, validator)
    var attempts by mutableIntStateOf(0)
    var target by mutableIntStateOf(0)
    // 标题栏回调在退出动画中仍可能存活，仅允许当前会话关闭或回填。
    lateinit var options: AppSheetOptions
    options = AppSheetOptions(
        insideMargin = DpSize.Zero,
        outsideMargin = DpSize.Zero,
        startAction = {
            AppIconButton(
                painter = painterResource(R.drawable.ic_tabler_x),
                contentDescription = stringResource(R.string.action_cancel),
                modifier = Modifier.padding(start = SpaceHorizontalMedium),
                onClick = {
                    if (AppBottomSheetState.config.value?.options === options) {
                        AppBottomSheetState.hide()
                        onDismissRequest?.invoke()
                    }
                },
            )
        },
        endAction = {
            AppIconButton(
                painter = painterResource(R.drawable.ic_tabler_check),
                contentDescription = stringResource(R.string.action_confirm),
                modifier = Modifier.padding(end = SpaceHorizontalMedium),
                onClick = confirm@{
                    if (AppBottomSheetState.config.value?.options !== options) return@confirm
                    val invalid = form.confirm { value ->
                        AppBottomSheetState.hide()
                        onConfirm(value)
                    }
                    if (invalid != null) {
                        target = errorIndex(invalid).coerceAtLeast(0)
                        attempts++
                    }
                },
            )
        },
    )
    AppBottomSheetState.showContent(
        title = title,
        onDismissRequest = onDismissRequest,
        options = options,
        content = {
            val draft by form.value.collectAsState()
            val errors by form.errors.collectAsState()
            AppFormBottomSheet(attempts, target, scrollFeedback) { content(draft, errors, form::update) }
        },
    )
}

/**
 * 弹层正文与预览共用布局，键盘避让由宿主负责。
 * @param attempts 提交失败次数，相同字段反复报错也重新定位
 * @param target 首错条目下标
 * @param scrollFeedback 是否启用越界回弹与跟随全局设置的滚动触感
 * @param content 正文条目
 */
@Composable
fun AppFormBottomSheet(
    attempts: Int = 0,
    target: Int = 0,
    scrollFeedback: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val state = rememberLazyListState()
    LaunchedEffect(attempts) {
        if (attempts > 0) state.scrollToItem(target)
    }
    val feedback = if (scrollFeedback) {
        val haptic = LocalAppSettings.current.enableScrollEndHaptic
        Modifier.fillMaxWidth()
            .then(if (haptic) Modifier.scrollEndHaptic() else Modifier)
            .overScrollVertical()
    } else Modifier
    LazyColumn(
        modifier = feedback,
        state = state,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        contentPadding = PaddingValues(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            top = SpaceVerticalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        content = content,
    )
}
