package com.joker.defthand.feature.record.api.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 录制分类。
 *
 * 分类只用于归类与筛选，不参与回放逻辑，也不限制宏的生效范围。
 *
 * @param id 分类唯一标识
 * @param name 分类显示名称
 * @author Joker.X
 */
@Serializable
data class RecordCategory(
    val id: String,
    val name: String,
)

/**
 * 回放设置。
 *
 * 属于某一个宏，切换宏时读取各自的配置，互不影响。
 *
 * @param showTrack 回放时是否绘制操作轨迹
 * @param speed 执行速度倍率，1 为原速
 * @param repeatCount 执行次数
 * @param delaySeconds 开始执行前的等待秒数
 * @author Joker.X
 */
@Serializable
data class RecordPlayback(
    val showTrack: Boolean = false,
    val speed: Int = 1,
    val repeatCount: Int = 1,
    val delaySeconds: Int = 0,
)

/**
 * 按键外观。
 *
 * 属于某一个宏，控制该宏悬浮按键的大小与透明度。
 *
 * @param size 按键大小百分比，100 为标准尺寸
 * @param alpha 按键透明度百分比，100 为不透明
 * @author Joker.X
 */
@Serializable
data class RecordAppearance(
    val size: Int = 100,
    val alpha: Int = 100,
)

/**
 * 录制宏的市场来源。
 *
 * 只有从市场方案导入或分享到市场的宏才携带来源信息，本地录制的宏没有来源；
 * 来源用于按方案版本检查更新，不参与回放逻辑。
 *
 * @param planId 市场方案 ID
 * @param version 已同步的方案版本号
 * @param updatedAt 最近一次同步来源的时间戳（毫秒）
 * @author Joker.X
 */
@Serializable
data class RecordMacroSource(
    val planId: Long,
    val version: Int,
    val updatedAt: Long,
)

/**
 * 录制宏。
 *
 * 一个宏是一段可回放的操作序列，附带独立的回放设置与按键外观；
 * 只有启用后的宏才会在屏幕上出现对应的悬浮按键。
 *
 * @param id 宏唯一标识
 * @param name 宏显示名称
 * @param categoryId 所属分类标识
 * @param enabled 是否启用，启用后显示悬浮按键
 * @param steps 录制的操作步骤
 * @param playback 回放设置
 * @param appearance 按键外观
 * @param source 市场来源信息，本地录制的宏为空
 * @author Joker.X
 */
@Serializable
data class RecordMacro(
    val id: String,
    val name: String,
    val categoryId: String,
    val enabled: Boolean = false,
    val steps: List<RecordStep> = emptyList(),
    val playback: RecordPlayback = RecordPlayback(),
    val appearance: RecordAppearance = RecordAppearance(),
    val source: RecordMacroSource? = null,
)

/**
 * 市场录制方案正文。
 *
 * 市场只保存方案名称与步骤列表，方案 ID、版本号与下载数由服务端在方案维度维护；
 * 正文解析忽略未知字段，兼容服务端注入的额外信息。
 *
 * @param name 方案名称
 * @param steps 操作步骤
 * @author Joker.X
 */
@Serializable
data class RecordPlanContent(
    val name: String = "",
    val steps: List<RecordStep> = emptyList(),
) {

    companion object {

        /** 正文解析器，市场正文可能带上服务端注入的额外字段。 */
        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        /**
         * 解析市场录制方案正文。
         *
         * @param text 方案正文 JSON
         * @return 解析后的方案正文
         * @throws kotlinx.serialization.SerializationException 正文不是合法 JSON 或字段类型不匹配时抛出
         * @author Joker.X
         */
        fun parse(text: String): RecordPlanContent = json.decodeFromString<RecordPlanContent>(text)
    }
}
