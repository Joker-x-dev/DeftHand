package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 声音与音量换算。
 *
 * 响铃模式的取值与系统的 RINGER_MODE 常量一致；音量百分比按通道的最小与最大档位换算为
 * 具体档位，读回时按档位比较，避免把百分比误差当成写入失败。
 *
 * @author Joker.X
 */
internal object AgentAudioContract {

    /** 静音模式取值。 */
    const val RINGER_MODE_SILENT = 0

    /** 振动模式取值。 */
    const val RINGER_MODE_VIBRATE = 1

    /** 正常响铃模式取值。 */
    const val RINGER_MODE_NORMAL = 2

    /**
     * 把响铃模式枚举转换为系统取值。
     *
     * @param mode 响铃模式
     * @return 系统取值
     * @author Joker.X
     */
    fun ringerModeOf(mode: AgentSoundMode): Int = when (mode) {
        AgentSoundMode.NORMAL -> RINGER_MODE_NORMAL
        AgentSoundMode.SILENT -> RINGER_MODE_SILENT
        AgentSoundMode.VIBRATE -> RINGER_MODE_VIBRATE
    }

    /**
     * 把系统响铃取值转换为模式名。
     *
     * @param ringerMode 系统取值
     * @return 模式名，取值未知时为 null
     * @author Joker.X
     */
    fun soundModeName(ringerMode: Int?): String? = when (ringerMode) {
        RINGER_MODE_NORMAL -> AgentSoundMode.NORMAL.mode
        RINGER_MODE_SILENT -> AgentSoundMode.SILENT.mode
        RINGER_MODE_VIBRATE -> AgentSoundMode.VIBRATE.mode
        else -> null
    }

    /**
     * 按百分比换算音量档位。
     *
     * @param minLevel 通道最小档位
     * @param maxLevel 通道最大档位
     * @param percent 目标百分比，取值 0 到 100
     * @return 换算后的档位
     * @author Joker.X
     */
    fun levelForPercent(minLevel: Int, maxLevel: Int, percent: Int): Int {
        val safeMin = minLevel.coerceAtLeast(0)
        val safeMax = maxLevel.coerceAtLeast(safeMin)
        val target = safeMin + (safeMax - safeMin) * percent.coerceIn(0, 100) / 100.0
        return target.toInt().coerceIn(safeMin, safeMax)
    }

    /**
     * 计算音量档位对应的百分比。
     *
     * @param minLevel 通道最小档位
     * @param maxLevel 通道最大档位
     * @param level 当前档位
     * @return 百分比，档位跨度无效时为 null
     * @author Joker.X
     */
    fun percentOf(minLevel: Int, maxLevel: Int, level: Int): Int? {
        val span = maxLevel - minLevel
        if (span <= 0) return if (level >= maxLevel) 100 else null
        return ((level - minLevel) * 100.0 / span).toInt().coerceIn(0, 100)
    }
}
