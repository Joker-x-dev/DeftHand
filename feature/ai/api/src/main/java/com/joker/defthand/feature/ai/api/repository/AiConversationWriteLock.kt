package com.joker.defthand.feature.ai.api.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex

/**
 * 会话写入互斥锁。
 *
 * 会话元信息仓库与消息转录仓库共享同一把锁：会话删除、清空与消息追加、转录替换在同一临界区内
 * 完成，避免消息写入落在已删除的会话上，也保证同一会话内的顺序号不重号。
 *
 * 锁不可重入，持锁路径内不得再调用另一个仓库的加锁方法。
 *
 * @author Joker.X
 */
@Singleton
class AiConversationWriteLock @Inject constructor() {

    /** 会话与消息共用的写入互斥锁。 */
    val mutex = Mutex()
}
