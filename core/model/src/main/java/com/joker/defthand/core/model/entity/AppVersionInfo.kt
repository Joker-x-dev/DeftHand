package com.joker.defthand.core.model.entity

import kotlinx.serialization.Serializable

/**
 * 应用版本信息。
 *
 * 服务端返回最新版本号与下载地址，客户端比对本地版本代码判断是否需要更新；
 * 下载地址已由服务端解析为直链，[thirdPartyUrl] 仅作兜底展示。
 *
 * @param hasNew 是否存在新版本
 * @param forceUpdate 是否强制更新，1 为强制
 * @param version 版本号字符串
 * @param versionCode 版本代码
 * @param url 安装包下载直链
 * @param thirdPartyUrl 网盘分享链接，直链解析失败时为空
 * @param description 更新说明
 * @author Joker.X
 */
@Serializable
data class AppVersionInfo(
    val hasNew: Boolean = false,
    val forceUpdate: Int = 0,
    val version: String = "",
    val versionCode: Int = 0,
    val url: String = "",
    val thirdPartyUrl: String? = null,
    val description: String = "",
) {

    /** 是否为强制更新。 */
    val isForceUpdate: Boolean
        get() = forceUpdate == 1
}
