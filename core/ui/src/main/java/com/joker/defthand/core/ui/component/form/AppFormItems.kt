package com.joker.defthand.core.ui.component.form

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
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
 *
 * 字段行与懒加载条目块按注册顺序交错渲染，字段定位下标会累计其前的全部可见条目，
 * 保证长列表拆分后的错误定位与列表实际位置一致。
 * @param K 表单字段类型
 */
class AppFormItems<K : Any> {
    /** 正文条目、锚点与懒加载块，保留注册顺序。 */
    private val entries = mutableListOf<Entry<K>>()

    /** 已占用的条目键与锚点键，保证稳定键唯一。 */
    private val keys = mutableSetOf<String>()

    /** 已映射的校验字段。 */
    private val targets = mutableSetOf<K>()

    /** 单个正文条目的声明。 */
    private sealed interface Entry<K>

    /** 直接渲染的正文条目，隐藏条目仍保留键与字段映射。 */
    private data class RowEntry<K>(
        val key: String,
        val field: K?,
        val visible: Boolean,
        val content: @Composable () -> Unit,
    ) : Entry<K>

    /** 仅参与字段定位的锚点，不产生列表条目。 */
    private data class AnchorEntry<K>(
        val field: K,
        val visible: Boolean,
    ) : Entry<K>

    /** 在当前位置追加的独立懒加载条目块。 */
    private data class LazyEntry<K>(
        val content: LazyListScope.() -> Unit,
    ) : Entry<K>

    /**
     * 注册可见条目，多个输入框可共享一个定位目标。
     * @param key 唯一稳定键
     * @param field 对应的校验字段
     * @param visible 是否展示，隐藏条目保留注册但不参与定位
     * @param content 正文内容
     */
    fun row(key: String, field: K? = null, visible: Boolean = true, content: @Composable () -> Unit) {
        require(keys.add(key)) { "重复的表单条目键 $key" }
        entries += RowEntry(key = key, field = field, visible = visible, content = content)
        if (field != null) {
            require(targets.add(field)) { "重复的表单字段 $field" }
        }
    }

    /**
     * 注册不产生列表条目的字段锚点，用于字段内容完全由后续懒加载条目承载的场景。
     *
     * 锚点定位到其后的第一个正文条目；锚点位于末尾且其后没有条目时返回空。
     * @param key 唯一稳定键
     * @param field 对应的校验字段
     * @param visible 是否参与定位，隐藏字段不参与校验与首错定位
     */
    fun anchor(key: String, field: K, visible: Boolean = true) {
        require(keys.add(key)) { "重复的表单条目键 $key" }
        require(targets.add(field)) { "重复的表单字段 $field" }
        entries += AnchorEntry(field = field, visible = visible)
    }

    /**
     * 在当前位置追加独立懒加载条目块，保留与字段行的注册顺序。
     *
     * 追加条目由调用方声明稳定键并直接挂载到列表，条目内容仅在可见时组合；
     * 字段定位下标按此前的可见条目累计，包含前面的懒加载条目块。
     * @param content 懒加载条目声明
     */
    fun lazyItems(content: LazyListScope.() -> Unit) {
        entries += LazyEntry(content)
    }

    /**
     * @param field 首个错误字段
     * @return 不含页面边缘占位的正文下标，未注册、隐藏或锚点后无条目时为空
     */
    fun indexOf(field: K): Int? {
        if (field !in targets) return null
        var index = 0
        var targetIndex: Int? = null
        var isAnchor = false
        for (entry in entries) {
            when (entry) {
                is RowEntry -> if (entry.visible) {
                    if (entry.field == field) targetIndex = index
                    index++
                }

                is AnchorEntry -> if (entry.field == field) {
                    if (!entry.visible) return null
                    targetIndex = index
                    isAnchor = true
                }

                is LazyEntry -> index += countLazyItems(entry.content)
            }
        }
        if (targetIndex == null) return null
        // 锚点指向其后的第一个条目，末尾锚点没有可滚动目标
        if (isAnchor && targetIndex == index) return null
        return targetIndex
    }

    /**
     * 所有相邻条目共同参与位移动画，懒加载块按注册位置插入。
     * @param scope 表单正文列表
     */
    fun render(scope: LazyListScope) {
        entries.forEach { entry ->
            when (entry) {
                is RowEntry -> if (entry.visible) scope.animatedPageItem(entry.key, entry.content)
                is AnchorEntry -> Unit
                is LazyEntry -> entry.content(scope)
            }
        }
    }

    /**
     * 统计懒加载块声明的条目数量，不执行任何条目内容。
     * @param block 懒加载条目声明
     * @return 条目总数
     */
    private fun countLazyItems(block: LazyListScope.() -> Unit): Int {
        val scope = CountingLazyListScope()
        scope.block()
        return scope.count
    }

    /** 仅统计条目数量的列表作用域，覆盖 Compose 懒加载条目注册入口。 */
    private class CountingLazyListScope : LazyListScope {
        /** 已声明的条目总数。 */
        var count: Int = 0
            private set

        override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
            count++
        }

        override fun items(
            count: Int,
            key: ((index: Int) -> Any)?,
            contentType: (index: Int) -> Any?,
            itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
        ) {
            this.count += count
        }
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
