package com.joker.defthand.core.designsystem.theme

import androidx.compose.ui.unit.dp

/**
 * 布局间距规范
 */

/**
 * 超大垂直间距：32dp
 * 适用场景：页面块与块之间的大间距，如不同功能模块之间的分隔
 */
val SpaceVerticalXXLarge = 32.dp

/**
 * 特大垂直间距：24dp
 * 适用场景：大模块内部的分隔，如卡片组之间的间距
 */
val SpaceVerticalXLarge = 24.dp

/**
 * 大垂直间距：16dp
 * 适用场景：卡片内部主要内容块之间的间距
 */
val SpaceVerticalLarge = 16.dp

/**
 * 中等垂直间距：12dp
 * 适用场景：内容区域的常规间距，如列表项之间的间距
 */
val SpaceVerticalMedium = 12.dp

/**
 * 小垂直间距：8dp
 * 适用场景：紧凑布局中的间距，如图标与文字之间
 */
val SpaceVerticalSmall = 8.dp

/**
 * 超小垂直间距：4dp
 * 适用场景：最小的垂直间隔，如紧凑排列的元素间距
 */
val SpaceVerticalXSmall = 4.dp

/**
 * 超大水平间距：32dp
 * 适用场景：页面左右边距，大型容器的内边距
 */
val SpaceHorizontalXXLarge = 32.dp

/**
 * 特大水平间距：24dp
 * 适用场景：大型容器内部的水平分隔
 */
val SpaceHorizontalXLarge = 24.dp

/**
 * 大水平间距：16dp
 * 适用场景：常规容器的左右边距，如卡片的内边距
 */
val SpaceHorizontalLarge = 16.dp

/**
 * 中等水平间距：12dp
 * 适用场景：中等容器的水平间距，如列表项的左右间距
 */
val SpaceHorizontalMedium = 12.dp

/**
 * 小水平间距：8dp
 * 适用场景：紧凑布局的水平间距，如图标与文字之间
 */
val SpaceHorizontalSmall = 8.dp

/**
 * 超小水平间距：4dp
 * 适用场景：最小的水平间隔，如紧凑排列的元素间距
 */
val SpaceHorizontalXSmall = 4.dp

/**
 * 常用于内边距的值
 * 大内边距：16dp
 * 适用场景：卡片、对话框等容器的内边距
 */
val SpacePaddingLarge = 16.dp

/**
 * 中等内边距：12dp
 * 适用场景：按钮、输入框等中型组件的内边距
 */
val SpacePaddingMedium = 12.dp

/**
 * 小内边距：8dp
 * 适用场景：紧凑型组件的内边距，如小型按钮
 */
val SpacePaddingSmall = 8.dp

/**
 * 超小内边距：4dp
 * 适用场景：最小的内边距，如标签、徽章等小组件
 */
val SpacePaddingXSmall = 4.dp

/**
 * 其他常用尺寸
 * 分割线高度：0.5dp
 * 适用场景：列表项之间的分割线、边框线等
 */
val SpaceDivider = 0.5.dp // 分割线高度

/**
 * 指示器高度：2dp
 * 适用场景：选中指示器、进度条等
 */
val SpaceIndicator = 2.dp // 指示器高度

/**
 * 顶栏控件高度：44dp
 * 适用场景：顶栏圆形图标按钮与模式胶囊，两者同高才能在同一行对齐
 */
val SizeTopBarControl = 44.dp

/**
 * 截图预览区高度：180dp
 * 适用场景：录制画面、节点检查等需要固定高度的画面占位区域
 */
val SizePreviewHeight = 180.dp

/**
 * 推荐标签高度：32dp
 * 适用场景：对话尾部横向排列的推荐标签，低于常规按钮高度以保持紧凑
 */
val SizeChipHeight = 32.dp

/**
 * 聊天图片预览宽度上限：320dp
 * 适用场景：对话流内生成图卡片与图片占位，宽屏下维持紧凑的媒体展示宽度
 */
val SizeChatImageMaxWidth = 320.dp

/**
 * 聊天单图预览高度：168dp
 * 适用场景：对话流内单张生成图，统一媒体高度，避免原图比例撑高消息气泡
 */
val SizeChatImagePreviewHeight = 168.dp

/**
 * 聊天多图缩略图高度：92dp
 * 适用场景：对话流内多张生成图的网格，每张缩略图采用固定高度与裁切填充
 */
val SizeChatImageThumbnailHeight = 92.dp

/**
 * 图标尺寸：12dp
 * 适用场景：行内最小指示图标，如步骤进入箭头、上下文压缩标记
 */
val SizeIconBadge = 12.dp

/**
 * 图标尺寸：14dp
 * 适用场景：与脚注文字同行的图标，如思考条目、工具步骤行
 */
val SizeIconInline = 14.dp

/**
 * 图标尺寸：16dp
 * 适用场景：卡片标题、统计行等常规内容区的图标
 */
val SizeIconCompact = 16.dp

/**
 * 图标尺寸：18dp
 * 适用场景：消息操作、播放控制等可点击操作按钮的图标
 */
val SizeIconAction = 18.dp

/**
 * 图标尺寸：20dp
 * 适用场景：列表、抽屉与设置分组的入口图标
 */
val SizeIconEntry = 20.dp

/**
 * 图标按钮最小触控尺寸：40dp
 * 适用场景：与 AppIconButton 同高的表单尾部槽位占位，使有无图标时输入卡片保持等高
 */
val SizeIconButton = 40.dp

/**
 * 图标尺寸：24dp
 * 适用场景：页面级图标、全屏预览控件与顶栏强调图标
 */
val SizeIconPage = 24.dp

/** 引导页平板内容宽度上限。 */
val SizeGuideContentMaxWidth = 520.dp

/** 引导页主插画的尺寸上限。 */
val SizeGuideArt = 256.dp

/** 欢迎页标志尺寸。 */
val SizeGuideLogo = 168.dp

/** 手写问候的画布高度。 */
val SizeGuideGreeting = 96.dp

/** 引导页短胶囊最小高度。 */
val SizeGuideActionHeight = 54.dp

/** 引导页文字过渡的最大模糊半径。 */
val SizeGuideBlur = 10.dp

/** 引导页标志与问候之间的间隔。 */
val SpaceGuideGreeting = 20.dp

/** 引导页问候与标题之间的间隔。 */
val SpaceGuideHeading = 18.dp
