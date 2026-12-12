package com.joker.defthand.feature.ai.api.model

/**
 * 灵动岛摄像头位置。
 *
 * @author Joker.X
 */
enum class AiIslandCameraPosition {
    /** 挖孔居中。 */
    CENTER,

    /** 挖孔在左。 */
    LEFT,

    /** 挖孔在右。 */
    RIGHT,
}

/**
 * AI 灵动岛外观配置。
 *
 * 不同机型挖孔位置、大小不一致，无法统一适配，改为由用户自行调节并持久化；
 * 悬浮窗服务无法依赖注入，因此配置以进程级单例承载。
 *
 * @param cameraPosition 摄像头（挖孔）位置，决定岛内文本/进度的排布与让位方向
 * @param offsetXDp 岛中心相对屏幕水平中心的偏移（dp，负为左）
 * @param offsetYDp 岛顶边距屏幕顶部的距离（dp）
 * @param widthDp 收起态胶囊宽度（dp）
 * @param cameraGapDp 给挖孔让位的宽度（dp）
 * @param heightDp 收起态胶囊高度（dp）
 * @param cornerDp 收起态圆角（dp）
 * @author Joker.X
 */
data class AiIslandConfig(
    val cameraPosition: AiIslandCameraPosition = AiIslandCameraPosition.CENTER,
    val offsetXDp: Int = 0,
    val offsetYDp: Int = 8,
    val widthDp: Int = 190,
    val cameraGapDp: Int = 26,
    val heightDp: Int = 34,
    val cornerDp: Int = 17,
) {
    /**
     * 将各数值项收敛到合法范围。
     *
     * 用于持久化前与用户输入后统一校正，避免越界值进入存储或渲染。
     *
     * @return 收敛后的配置
     * @author Joker.X
     */
    fun normalized(): AiIslandConfig = copy(
        offsetXDp = offsetXDp.coerceIn(OFFSET_X_RANGE),
        offsetYDp = offsetYDp.coerceIn(OFFSET_Y_RANGE),
        widthDp = widthDp.coerceIn(WIDTH_RANGE),
        cameraGapDp = cameraGapDp.coerceIn(CAMERA_GAP_RANGE),
        heightDp = heightDp.coerceIn(HEIGHT_RANGE),
        cornerDp = cornerDp.coerceIn(CORNER_RANGE),
    )

    /**
     * 收起态文本允许的最大宽度（dp）。
     *
     * 扣掉挖孔让位块与右侧进度的占位，并保证一个最小可读宽度；超出该宽度时跑马灯。
     *
     * @return 文本最大宽度（dp）
     * @author Joker.X
     */
    fun textMaxWidthDp(): Int =
        (widthDp - cameraGapDp - TEXT_RESERVED_DP).coerceAtLeast(MIN_TEXT_WIDTH_DP)

    companion object {
        /** 收起态宽度可调范围。 */
        val WIDTH_RANGE = 120..360

        /** 挖孔让位宽度可调范围。 */
        val CAMERA_GAP_RANGE = 0..120

        /** 收起态高度可调范围。 */
        val HEIGHT_RANGE = 28..60

        /** 收起态圆角可调范围。 */
        val CORNER_RANGE = 0..30

        /** 水平偏移可调范围。 */
        val OFFSET_X_RANGE = -420..420

        /** 顶部边距可调范围（相对状态栏下沿，可为负以移入状态栏带内）。 */
        val OFFSET_Y_RANGE = -60..140

        /** 文本两侧预留宽度：左右内边距、间距与进度字宽。 */
        private const val TEXT_RESERVED_DP = 72

        /** 文本最小可读宽度。 */
        private const val MIN_TEXT_WIDTH_DP = 40
    }
}
