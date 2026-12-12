package com.joker.defthand.core.sdk

/**
 * 三方 SDK 配置常量。
 *
 * 所有 SDK 的 AppKey / AppId 集中在此，便于统一维护、审计与构建期替换。
 *
 * @author Joker.X
 */
object SdkConfig {

    /**
     * QQ 应用 ID
     *
     * 需与后端 `module.user.qq.appId` 保持一致，否则后端校验 QQ 令牌会失败。
     */
    const val QQ_APP_ID = "1904026159"

    /** 友盟统计 AppKey。 */
    const val UMENG_APP_KEY = "6af6738b6545637cd65ce39b"

    /** 友盟渠道标识。 */
    const val UMENG_CHANNEL = "official"
}
