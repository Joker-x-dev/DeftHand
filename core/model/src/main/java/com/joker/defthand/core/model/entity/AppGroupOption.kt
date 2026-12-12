package com.joker.defthand.core.model.entity

import androidx.annotation.StringRes
import com.joker.defthand.core.resource.R

/**
 * 应用分组筛选标记。
 *
 * 以位掩码组合多个分组，对应 gkd 的「分组」多选项；`flag` 用于持久化在应用设置中。
 *
 * @param flag 位标记
 * @param labelResId 显示名称资源 ID
 * @author Joker.X
 */
enum class AppGroupOption(val flag: Int, @StringRes val labelResId: Int) {
    /** 系统应用。 */
    SystemApp(1 shl 0, R.string.app_group_system),

    /** 用户应用。 */
    UserApp(1 shl 1, R.string.app_group_user),

    /** 未安装应用。 */
    UninstalledApp(1 shl 2, R.string.app_group_uninstalled),
    ;

    /**
     * 判断标记是否命中该分组。
     *
     * @param flags 分组标记组合
     * @return 命中时返回 true
     * @author Joker.X
     */
    fun include(flags: Int): Boolean = flags and flag != 0

    /**
     * 反转该分组标记。
     *
     * @param flags 分组标记组合
     * @return 反转后的标记组合
     * @author Joker.X
     */
    fun invert(flags: Int): Int = flags xor flag

    companion object {
        /** 已安装应用分组，应用列表页只列已安装应用时使用，与 gkd 一致。 */
        val normalObjects: List<AppGroupOption> = listOf(SystemApp, UserApp)

        /** 全部分组，顺序即菜单展示顺序。 */
        val objects: List<AppGroupOption> = listOf(SystemApp, UserApp, UninstalledApp)
    }
}
