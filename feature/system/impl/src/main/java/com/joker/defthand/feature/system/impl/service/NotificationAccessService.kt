package com.joker.defthand.feature.system.impl.service

import android.service.notification.NotificationListenerService

/**
 * 通知使用权宿主服务。
 *
 * 系统只在声明该服务的应用内开放「通知使用权」授权入口，服务本身不处理通知内容；
 * 历史通知读取由需要该数据的业务在取得授权后按需实现。
 *
 * @author Joker.X
 */
class NotificationAccessService : NotificationListenerService()
