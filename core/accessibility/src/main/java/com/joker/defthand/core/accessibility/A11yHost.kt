package com.joker.defthand.core.accessibility

/**
 * 无障碍宿主。
 *
 * 系统无障碍服务同时提供通道、窗口宿主与快照来源三项能力，
 * 统一由本接口描述，供 [A11yRuntime] 按实例身份整体装配与解绑。
 *
 * @author Joker.X
 */
interface A11yHost : A11yChannelHost, A11yWindowHost, A11ySnapshotSource
