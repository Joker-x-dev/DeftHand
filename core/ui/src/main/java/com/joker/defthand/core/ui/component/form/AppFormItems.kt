package com.joker.defthand.core.ui.component.form

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel

/**
 * 按当前正文声明顺序关联字段与稳定条目键，包含不参与校验的标题和说明。
 * @param K 表单字段类型
 */
class AppFormItems<K : Any> {
    /** 正文条目及其可见状态，保留插入顺序。 */
    private val rows = linkedMapOf<String, Row>()

    /** 校验字段所属的正文条目。 */
    private val targets = mutableMapOf<K, String>()

    /** 追加在字段行之后的独立懒加载条目块，保留注册顺序。 */
    private val lazyBlocks = mutableListOf<LazyListScope.() -> Unit>()

    /** 单个正文条目，隐藏条目仍保留键与字段映射。 */
    private data class Row(
        val visible: Boolean,
        val content: @Composable () -> Unit,
    )

    /**
     * 注册可见条目，多个输入框可共享一个定位目标。
     * @param key 唯一稳定键
     * @param field 对应的校验字段
     * @param visible 是否展示，隐藏条目保留注册但不参与定位
     * @param content 正文内容
     */
    fun row(key: String, field: K? = null, visible: Boolean = true, content: @Composable () -> Unit) {
        require(key !in rows) { "重复的表单条目键 $key" }
        rows[key] = Row(visible = visible, content = content)
        if (field != null) {
            require(field !in targets) { "重复的表单字段 $field" }
            targets[field] = key
        }
    }

    /**
     * 在全部字段行之后追加独立懒加载条目块。
     *
     * 追加条目由调用方声明稳定键并直接挂载到列表，字段定位下标仅按已注册可见字段行计算，
     * 不受追加条目数量和显隐影响。
     *
     * @param content 懒加载条目声明
     */
    fun lazyItems(content: LazyListScope.() -> Unit) {
        lazyBlocks += content
    }

    /**
     * @param field 首个错误字段
     * @return 不含页面边缘占位的正文下标，未注册时为空
     */
    fun indexOf(field: K): Int? {
        val key = targets[field] ?: return null
        return rows.filterValues { it.visible }.keys.indexOf(key).takeIf { it >= 0 }
    }

    /**
     * 所有相邻条目共同参与位移动画。
     * @param scope 表单正文列表
     */
    fun render(scope: LazyListScope) {
        rows.forEach { (key, row) ->
            if (row.visible) scope.animatedPageItem(key, row.content)
        }
        lazyBlocks.forEach { block -> scope.block() }
    }
}

/**
 * 组合字段的行内错误提示，收起期间保留上一条文案以维持退出高度。
 * @param message 当前错误，空值时收起
 */
@Composable
fun AppFormFieldError(message: String?) {
    var lastMessage by remember { mutableStateOf("") }
    if (!message.isNullOrEmpty()) SideEffect { lastMessage = message }
    AppExpandableGroupContent(expanded = !message.isNullOrEmpty()) {
        AppText(
            text = message?.takeIf { it.isNotEmpty() } ?: lastMessage,
            level = AppTextLevel.CAPTION,
            color = AppColors.error,
            modifier = Modifier.padding(horizontal = SpaceHorizontalXSmall),
        )
    }
}
