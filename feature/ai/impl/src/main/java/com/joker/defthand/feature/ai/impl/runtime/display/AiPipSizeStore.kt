package com.joker.defthand.feature.ai.impl.runtime.display

import com.joker.defthand.core.foundation.util.storage.MMKVUtils

/**
 * 小窗缩放系数存储。
 *
 * 缩放系数是小窗唯一的尺寸来源：窗口宽高都由它乘以基准宽度再按画面比例换算，
 * 因此只存一个浮点量即可还原上次的大小。取值超出范围时按边界收敛，避免历史脏数据撑破窗口。
 *
 * @author Joker.X
 */
object AiPipSizeStore {

    /** 最小缩放系数，对应挂起态。 */
    const val MIN_SCALE = 0.4f

    /** 最大缩放系数。 */
    const val MAX_SCALE = 1.6f

    /** 默认缩放系数，对应首次打开与「重置」后的尺寸。 */
    const val DEFAULT_SCALE = 1f

    /** MMKV 键名：小窗缩放系数。 */
    private const val KEY_PIP_SCALE = "ai_pip_scale"

    /**
     * 读取上次使用的缩放系数。
     *
     * @return 收敛到合法区间的缩放系数
     * @author Joker.X
     */
    fun read(): Float {
        val stored = MMKVUtils.getFloat(KEY_PIP_SCALE, DEFAULT_SCALE).coerceIn(MIN_SCALE, MAX_SCALE)
        // 挂起态只是临时状态，不作为下次打开时的尺寸。
        return if (stored <= MIN_SCALE) DEFAULT_SCALE else stored
    }

    /**
     * 写入缩放系数。
     *
     * @param value 缩放系数
     * @author Joker.X
     */
    fun write(value: Float) {
        MMKVUtils.putFloat(KEY_PIP_SCALE, value.coerceIn(MIN_SCALE, MAX_SCALE))
    }
}
