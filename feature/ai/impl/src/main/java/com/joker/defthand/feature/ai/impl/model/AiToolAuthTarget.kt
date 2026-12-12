package com.joker.defthand.feature.ai.impl.model


/**
 * 工具能力补齐入口。
 *
 * 只描述跳转目标，具体页面由界面层调用模块 Navigator 打开。
 *
 * @author Joker.X
 */
internal enum class AiToolAuthTarget {

    /** 开启高级权限页面，覆盖 Root 与 Shizuku。 */
    PRIVILEGE_SERVICE,

    /** 权限中心页面，覆盖无障碍、通知、使用情况、定位与日历。 */
    PERMISSION_CENTER,
}
