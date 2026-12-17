package com.joker.defthand.feature.ai.api.datastore

/**
 * 音色预设。
 *
 * @param id 厂商接口使用的真实音色标识
 * @param name 可读中文名称
 * @param summary 音色特点说明
 * @author Joker.X
 */
data class AiSpeechVoicePreset(
    val id: String,
    val name: String,
    val summary: String = "",
)

/**
 * 账号动态音色分类。
 *
 * @author Joker.X
 */
enum class AiAccountVoiceCategory {

    /** 声音复刻。 */
    CLONED,

    /** 音色设计。 */
    DESIGNED,

    /** 系统预置音色。 */
    SYSTEM,

    /** 其他来源。 */
    OTHER,
}

/**
 * 账号可用音色。
 *
 * @param id 音色标识
 * @param name 展示名称
 * @param category 音色分类
 * @param description 音色特点说明
 * @param language 语言代码，未知时为空字符串
 * @author Joker.X
 */
data class AiAccountVoice(
    val id: String,
    val name: String,
    val category: AiAccountVoiceCategory,
    val description: String = "",
    val language: String = "",
)

/**
 * 语音音色预置目录。
 *
 * 按模型世代或服务商分组维护可读名称与真实音色标识的映射；目录只作为选择辅助，
 * 不限制用户填写自定义音色标识。模型切换导致分组变化时，内置预置音色按映射迁移，
 * 自定义音色标识保持原样。
 *
 * @author Joker.X
 */
object AiSpeechVoiceCatalog {

    /** 千问分组。 */
    const val GROUP_QWEN = "qwen"

    /** 豆包 2.0 分组。 */
    const val GROUP_DOUBAO_V2 = "doubao_v2"

    /** 豆包 3.0 分组。 */
    const val GROUP_DOUBAO_V3 = "doubao_v3"

    /** 豆包声音复刻分组。 */
    const val GROUP_DOUBAO_ICL = "doubao_icl"

    /** Gemini 分组。 */
    const val GROUP_GEMINI = "gemini"

    /** MiniMax 分组。 */
    const val GROUP_MINIMAX = "minimax"

    /** MiMo 分组。 */
    const val GROUP_MIMO = "mimo"

    /** DeepSeek 分组。 */
    const val GROUP_DEEPSEEK = "deepseek"

    /** OpenAI 兼容分组。 */
    const val GROUP_OPENAI = "openai"

    /** 千问预置音色。 */
    private val qwen = listOf(
        AiSpeechVoicePreset("Cherry", "芊悦", "女声 · 自然亲切"),
        AiSpeechVoicePreset("Serena", "苏瑶", "女声 · 温和知性"),
        AiSpeechVoicePreset("Ethan", "晨煦", "男声 · 阳光沉稳"),
        AiSpeechVoicePreset("Chelsie", "千雪", "女声 · 清亮灵动"),
        AiSpeechVoicePreset("Momo", "茉兔", "女声 · 萌趣俏皮"),
        AiSpeechVoicePreset("Vivian", "十三", "女声 · 率性清冷"),
        AiSpeechVoicePreset("Moon", "月白", "男声 · 清朗温柔"),
        AiSpeechVoicePreset("Maia", "四月", "女声 · 知性温柔"),
        AiSpeechVoicePreset("Kai", "凯", "男声 · 磁性沉稳"),
        AiSpeechVoicePreset("Nofish", "不吃鱼", "男声 · 活泼少年"),
        AiSpeechVoicePreset("Bella", "萌宝", "女声 · 可爱俏皮"),
        AiSpeechVoicePreset("Katerina", "卡捷琳娜", "女声 · 异域柔情"),
        AiSpeechVoicePreset("Vincent", "田叔", "男声 · 成熟稳重"),
        AiSpeechVoicePreset("Neil", "阿闻", "男声 · 新闻播报"),
        AiSpeechVoicePreset("Dylan", "晓东", "男声 · 北京话"),
        AiSpeechVoicePreset("Jada", "阿珍", "女声 · 上海话"),
    )

    /** 豆包 2.0 预置音色。 */
    private val doubaoV2 = listOf(
        AiSpeechVoicePreset("zh_female_vv_uranus_bigtts", "Vivi", "女声 · 自然亲切"),
        AiSpeechVoicePreset("zh_female_xiaohe_uranus_bigtts", "小何", "女声 · 温柔知性"),
        AiSpeechVoicePreset("zh_male_m191_uranus_bigtts", "云舟", "男声 · 沉稳温和"),
        AiSpeechVoicePreset("zh_male_taocheng_uranus_bigtts", "小天", "男声 · 阳光活泼"),
        AiSpeechVoicePreset("zh_male_liufei_uranus_bigtts", "刘飞", "男声 · 磁性成熟"),
        AiSpeechVoicePreset("zh_female_qingxinnvsheng_uranus_bigtts", "清新女声", "女声 · 清新自然"),
        AiSpeechVoicePreset("zh_female_cancan_uranus_bigtts", "知性灿灿", "女声 · 知性亲和"),
        AiSpeechVoicePreset("zh_female_tianmeixiaoyuan_uranus_bigtts", "甜美小源", "女声 · 甜美明亮"),
        AiSpeechVoicePreset("zh_female_tianmeitaozi_uranus_bigtts", "甜美桃子", "女声 · 甜美俏皮"),
        AiSpeechVoicePreset("zh_female_shuangkuaisisi_uranus_bigtts", "爽快思思", "女声 · 爽朗干脆"),
        AiSpeechVoicePreset("zh_female_linjianvhai_uranus_bigtts", "邻家女孩", "女声 · 邻家清新"),
        AiSpeechVoicePreset("zh_male_shaonianzixin_uranus_bigtts", "少年梓辛", "男声 · 少年清朗"),
        AiSpeechVoicePreset("zh_male_wennuanahu_uranus_bigtts", "温暖阿虎", "男声 · 温暖厚重"),
        AiSpeechVoicePreset("zh_male_ruyayichen_uranus_bigtts", "儒雅逸辰", "男声 · 儒雅从容"),
        AiSpeechVoicePreset("zh_male_jieshuoxiaoming_uranus_bigtts", "解说小明", "男声 · 解说有力"),
        AiSpeechVoicePreset("zh_male_shenyeboke_uranus_bigtts", "深夜播客", "男声 · 低沉电台"),
    )

    /** 豆包 3.0 预置音色。 */
    private val doubaoV3 = listOf(
        AiSpeechVoicePreset("multi_female_vv_v3_uranus_bigtts", "Vivi 3.0", "多语种女声 · 自然亲切"),
        AiSpeechVoicePreset("multi_female_xiaohe_v3_uranus_bigtts", "小荷 3.0", "多语种女声 · 温柔知性"),
        AiSpeechVoicePreset("multi_female_tuanzi_v3_uranus_bigtts", "团子 3.0", "多语种女声 · 软萌活泼"),
        AiSpeechVoicePreset("multi_female_dacey_v3_uranus_bigtts", "Dacey 3.0", "多语种女声 · 知性大方"),
        AiSpeechVoicePreset("multi_male_alex_v3_uranus_bigtts", "Alex 3.0", "多语种男声 · 沉稳磁性"),
    )

    /** Gemini 预置音色。 */
    private val gemini = listOf(
        AiSpeechVoicePreset("Kore", "Kore", "坚定清晰"),
        AiSpeechVoicePreset("Puck", "Puck", "活泼轻快"),
        AiSpeechVoicePreset("Charon", "Charon", "沉稳知性"),
        AiSpeechVoicePreset("Aoede", "Aoede", "清亮自在"),
        AiSpeechVoicePreset("Zephyr", "Zephyr", "明亮自信"),
        AiSpeechVoicePreset("Leda", "Leda", "年轻活力"),
        AiSpeechVoicePreset("Sulafat", "Sulafat", "温暖柔和"),
        AiSpeechVoicePreset("Achernar", "Achernar", "轻柔细腻"),
    )

    /** MiniMax 预置音色。 */
    private val minimax = listOf(
        AiSpeechVoicePreset("female-chengshu", "成熟女声", "女声 · 沉稳知性"),
        AiSpeechVoicePreset("female-tianmei", "甜美女声", "女声 · 甜美元气"),
        AiSpeechVoicePreset("female-shaonv", "少女音", "女声 · 清纯灵动"),
        AiSpeechVoicePreset("female-yujie", "御姐音", "女声 · 冷艳妩媚"),
        AiSpeechVoicePreset("male-qn-qingse", "青涩青年", "男声 · 清澈年轻"),
        AiSpeechVoicePreset("male-qn-jingying", "精英青年", "男声 · 沉稳干练"),
        AiSpeechVoicePreset("Chinese (Mandarin)_Reliable_Executive", "可靠主管", "男声 · 可靠沉稳"),
        AiSpeechVoicePreset("Chinese (Mandarin)_News_Anchor", "新闻主播", "女声 · 播报清晰"),
    )

    /** MiMo 预置音色。 */
    private val mimo = listOf(
        AiSpeechVoicePreset("mimo_default", "默认音色", "随服务区域自动选择"),
        AiSpeechVoicePreset("冰糖", "冰糖", "中文女声 · 清甜明亮"),
        AiSpeechVoicePreset("茉莉", "茉莉", "中文女声 · 温柔清新"),
        AiSpeechVoicePreset("苏打", "苏打", "中文男声 · 清朗少年"),
        AiSpeechVoicePreset("白桦", "白桦", "中文男声 · 沉稳温暖"),
        AiSpeechVoicePreset("Mia", "Mia", "英文女声 · 自然亲切"),
        AiSpeechVoicePreset("Chloe", "Chloe", "英文女声 · 温柔知性"),
        AiSpeechVoicePreset("Milo", "Milo", "英文男声 · 阳光活泼"),
        AiSpeechVoicePreset("Dean", "Dean", "英文男声 · 磁性成熟"),
    )

    /** DeepSeek 预置音色。 */
    private val deepseek = listOf(
        AiSpeechVoicePreset("stella", "海星", "女声 · 自然亲切"),
        AiSpeechVoicePreset("tide", "暗潮", "男声 · 低沉磁性"),
    )

    /** OpenAI 兼容预置音色。 */
    private val openai = listOf(
        AiSpeechVoicePreset("alloy", "Alloy", "中性 · 平衡自然"),
        AiSpeechVoicePreset("ash", "Ash", "男声 · 沉稳清晰"),
        AiSpeechVoicePreset("ballad", "Ballad", "男声 · 柔和叙事"),
        AiSpeechVoicePreset("coral", "Coral", "女声 · 温暖明亮"),
        AiSpeechVoicePreset("echo", "Echo", "男声 · 清晰有力"),
        AiSpeechVoicePreset("fable", "Fable", "中性 · 故事感"),
        AiSpeechVoicePreset("nova", "Nova", "女声 · 活力亲切"),
        AiSpeechVoicePreset("onyx", "Onyx", "男声 · 低沉浑厚"),
        AiSpeechVoicePreset("sage", "Sage", "女声 · 知性从容"),
        AiSpeechVoicePreset("shimmer", "Shimmer", "女声 · 柔和细腻"),
        AiSpeechVoicePreset("verse", "Verse", "男声 · 诗意流畅"),
    )

    /** 豆包 2.0 到 3.0 的同名人设映射。 */
    private val doubaoV2ToV3 = mapOf(
        "zh_female_vv_uranus_bigtts" to "multi_female_vv_v3_uranus_bigtts",
        "zh_female_xiaohe_uranus_bigtts" to "multi_female_xiaohe_v3_uranus_bigtts",
    )

    /** 豆包 3.0 到 2.0 的同名人设映射。 */
    private val doubaoV3ToV2 = doubaoV2ToV3.entries.associate { (v2, v3) -> v3 to v2 }

    /**
     * 读取指定分组的预置音色。
     *
     * @param group 音色分组
     * @return 预置音色列表，未知分组为空列表
     * @author Joker.X
     */
    fun presetsForGroup(group: String): List<AiSpeechVoicePreset> = when (group) {
        GROUP_QWEN -> qwen
        GROUP_DOUBAO_V2 -> doubaoV2
        GROUP_DOUBAO_V3 -> doubaoV3
        GROUP_DOUBAO_ICL -> emptyList()
        GROUP_GEMINI -> gemini
        GROUP_MINIMAX -> minimax
        GROUP_MIMO -> mimo
        GROUP_DEEPSEEK -> deepseek
        GROUP_OPENAI -> openai
        else -> emptyList()
    }

    /**
     * 模型切换导致音色分组变化时，只自动迁移原分组的内置预置音色。
     *
     * 新分组已包含当前音色时保持不变；原值为空或属于原分组的预置音色时，按豆包世代映射迁移，
     * 无法映射时取新分组首个预置音色；用户自定义音色标识保持原样。
     *
     * @param currentVoice 当前音色标识
     * @param previousGroup 切换前分组
     * @param nextGroup 切换后分组
     * @return 迁移后的音色标识
     * @author Joker.X
     */
    fun reconcileVoiceForGroup(
        currentVoice: String,
        previousGroup: String,
        nextGroup: String,
    ): String {
        if (previousGroup == nextGroup) return currentVoice
        val trimmed = currentVoice.trim()
        val nextPresets = presetsForGroup(nextGroup)
        if (trimmed.isNotEmpty() && nextPresets.any { it.id == trimmed }) {
            return trimmed
        }
        val previousPresets = presetsForGroup(previousGroup)
        val wasBuiltInOrBlank = trimmed.isEmpty() || previousPresets.any { it.id == trimmed }
        if (!wasBuiltInOrBlank) return currentVoice
        if (previousGroup == GROUP_DOUBAO_V2 && nextGroup == GROUP_DOUBAO_V3) {
            doubaoV2ToV3[trimmed]?.let { return it }
        } else if (previousGroup == GROUP_DOUBAO_V3 && nextGroup == GROUP_DOUBAO_V2) {
            doubaoV3ToV2[trimmed]?.let { return it }
        }
        return nextPresets.firstOrNull()?.id.orEmpty()
    }
}
