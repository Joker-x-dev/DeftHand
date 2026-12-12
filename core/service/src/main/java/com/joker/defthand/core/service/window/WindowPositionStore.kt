package com.joker.defthand.core.service.window

/**
 * 悬浮窗位置存储。
 *
 * 悬浮窗基类需要读写上次位置，但位置持久化由持有设置存储的业务域负责，
 * 因此以可空提供者解耦：未注册提供者时位置不持久化，窗口仍可正常拖动。
 *
 * @author Joker.X
 */
object WindowPositionStore {

    /**
     * 悬浮窗位置读写实现。
     *
     * @author Joker.X
     */
    interface Provider {

        /**
         * 读取指定悬浮窗的持久化位置。
         *
         * @param key 悬浮窗标识
         * @return 位置坐标，未记录时返回空
         * @author Joker.X
         */
        fun read(key: String): List<Int>?

        /**
         * 记录指定悬浮窗的位置。
         *
         * @param key 悬浮窗标识
         * @param x 横向坐标
         * @param y 纵向坐标
         * @author Joker.X
         */
        fun write(key: String, x: Int, y: Int)
    }

    /** 当前注册的位置提供者。 */
    @Volatile
    private var provider: Provider? = null

    /**
     * 注册位置提供者。
     *
     * @param provider 位置提供者，为空表示不持久化位置
     * @author Joker.X
     */
    fun register(provider: Provider?) {
        this.provider = provider
    }

    /**
     * 读取指定悬浮窗的持久化位置。
     *
     * @param key 悬浮窗标识
     * @return 位置坐标，未记录或未注册提供者时返回空
     * @author Joker.X
     */
    fun read(key: String): List<Int>? = provider?.read(key)

    /**
     * 记录指定悬浮窗的位置。
     *
     * @param key 悬浮窗标识
     * @param x 横向坐标
     * @param y 纵向坐标
     * @author Joker.X
     */
    fun write(key: String, x: Int, y: Int) {
        provider?.write(key, x, y)
    }
}
