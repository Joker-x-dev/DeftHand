package com.joker.defthand.feature.common.impl.view

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.isInDarkTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.appbar.BackButton
import com.joker.defthand.core.ui.component.image.ImageViewerBackground
import com.joker.defthand.core.ui.component.image.isDataUrlImage
import com.joker.defthand.core.ui.component.image.sharedElementImage
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.common.api.image.ImagePreview
import com.joker.defthand.feature.common.api.image.imagePreviewSharedElementKey
import com.joker.defthand.feature.common.api.navigation.CommonRoutes
import com.joker.defthand.feature.common.impl.R
import com.joker.defthand.feature.common.impl.component.image.ImageDecodeMaxSize
import com.joker.defthand.feature.common.impl.component.image.InlineImageState
import com.joker.defthand.feature.common.impl.component.image.rememberInlineImage
import com.joker.defthand.feature.common.impl.state.ImageViewerUiState
import com.joker.defthand.feature.common.impl.viewmodel.ImageViewerViewModel
import com.jvziyaoyao.scale.image.pager.ImagePager
import com.jvziyaoyao.scale.image.viewer.AnyComposable
import com.jvziyaoyao.scale.image.viewer.ModelProcessor
import com.jvziyaoyao.scale.zoomable.pager.PagerGestureScope
import com.jvziyaoyao.scale.zoomable.pager.ZoomablePagerState
import com.jvziyaoyao.scale.zoomable.pager.rememberZoomablePagerState
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 图片查看页面路由入口。
 *
 * @param navKey 页面路由参数，携带预览令牌
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun ImageViewerRoute(
    navKey: CommonRoutes.ImageViewer,
    viewModel: ImageViewerViewModel = hiltViewModel<
        ImageViewerViewModel,
        ImageViewerViewModel.Factory,
        >(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 页面阶段：图片地址可用或预览令牌已失效。
    val uiState = viewModel.uiState

    ImageViewerScreen(
        uiState = uiState,
        images = viewModel.images,
        initialIndex = viewModel.initialIndex,
        sharedElementKeyPrefix = viewModel.sharedElementKeyPrefix,
    )
}

/**
 * 图片查看页面骨架。
 *
 * 全屏深色底承载图片内容，不显示顶部栏，返回入口与页码由内容层叠加在图片之上。
 *
 * @param uiState 页面阶段
 * @param images 图片地址列表
 * @param initialIndex 初始显示的图片下标
 * @param sharedElementKeyPrefix 共享元素键前缀，为空时不做共享元素过渡
 * @author Joker.X
 */
@Composable
internal fun ImageViewerScreen(
    uiState: ImageViewerUiState = ImageViewerUiState.Ready,
    images: List<String> = listOf(PreviewImageDataUrl),
    initialIndex: Int = 0,
    sharedElementKeyPrefix: String? = null,
) {
    // 深色图片页需要浅色系统栏图标，离开页面时按主题恢复。
    ImageViewerSystemBarEffect()

    AppScaffold(
        // 查看页固定深色底，图片与控件都绘制在该底色之上。
        backgroundColor = ImageViewerBackground,
        // 顶部栏由内容层的悬浮控件承担，骨架不绘制标题与返回按钮。
        showBackIcon = false,
        useLargeTopBar = false,
        nestedScrollInScaffold = false,
        blurEnabled = false,
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            ImageViewerUiState.Empty -> ImageViewerUnavailableContent(
                contentPadding = paddingValues,
                onClose = { navigateBack() },
            )

            ImageViewerUiState.Ready -> ImageViewerContent(
                images = images,
                initialIndex = initialIndex,
                sharedElementKeyPrefix = sharedElementKeyPrefix,
                contentPadding = paddingValues,
                onClose = { navigateBack() },
            )
        }
    }
}

/**
 * 图片查看内容。
 *
 * 深色底上按页承载可缩放图片：单击任意位置关闭，向下拖动图片超过阈值同样关闭，
 * 拖动未达阈值时回弹。放大状态下向下拖动用于平移图片，不触发关闭。
 *
 * @param images 图片地址列表
 * @param initialIndex 初始显示的图片下标
 * @param sharedElementKeyPrefix 共享元素键前缀
 * @param contentPadding 页面安全区内边距，只用于顶部悬浮控件
 * @param onClose 关闭查看页回调
 * @author Joker.X
 */
@Composable
private fun ImageViewerContent(
    images: List<String>,
    initialIndex: Int,
    sharedElementKeyPrefix: String?,
    contentPadding: PaddingValues,
    onClose: () -> Unit,
) {
    // 分页状态：初始页取路由参数，页数由图片地址数量决定。
    val pagerState = rememberZoomablePagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex.coerceAtLeast(0)),
        pageCount = { images.size },
    )
    val scope = rememberCoroutineScope()
    // 下拉位移：X 跟随手指横向移动，Y 同时决定缩小比例与关闭判定。
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    // 手势起点横坐标，用于换算横向跟随位移。
    var dragStartX by remember { mutableFloatStateOf(0f) }
    // 容器高度：换算下拉缩放比例。
    var containerHeight by remember { mutableIntStateOf(0) }
    // 仅在原始缩放比例下接管下拉关闭手势。
    var dragInProgress by remember { mutableStateOf(false) }
    // 松手后的回弹动画：再次下拉时先取消，避免两个动画同时改写位移。
    var settleJob by remember { mutableStateOf<Job?>(null) }
    // 未达关闭阈值时回到初始位置，两个方向的位移同时收敛。
    val resetDrag: () -> Unit = {
        settleJob = scope.launch {
            coroutineScope {
                launch {
                    animate(
                        initialValue = dragOffsetX,
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = DragSettleMillis),
                    ) { value, _ -> dragOffsetX = value }
                }
                launch {
                    animate(
                        initialValue = dragOffsetY,
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = DragSettleMillis),
                    ) { value, _ -> dragOffsetY = value }
                }
            }
        }
    }
    if (sharedElementKeyPrefix != null && images.size > 1) {
        // 只在页码改变时移动来源，拖动和回弹的逐帧位移不触发列表重组。
        LaunchedEffect(pagerState, sharedElementKeyPrefix, initialIndex) {
            snapshotFlow { pagerState.currentPage }.collect { page ->
                ImagePreview.updateReturnTarget(sharedElementKeyPrefix, initialIndex, page)
            }
        }
        DisposableEffect(sharedElementKeyPrefix, initialIndex) {
            onDispose { ImagePreview.updateReturnTarget(sharedElementKeyPrefix, initialIndex, initialIndex) }
        }
    }
    // 图片展示模型：位图或画笔统一交给查看页处理器绘制。
    val processor = remember {
        ModelProcessor(
            ViewerImageModel::class to { model, _ ->
                ViewerImageContent(model = model as ViewerImageModel)
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size -> containerHeight = size.height }
            .pointerInput(pagerState) {
                detectVerticalDragGestures(
                    onDragStart = { start ->
                        // 重新接管手势时先终止上一次的回弹动画。
                        settleJob?.cancel()
                        dragStartX = start.x
                        // 放大状态下纵向拖动用于平移图片，接管范围收敛到原始比例。
                        val scale = pagerState.zoomableViewState.value?.scale?.value ?: 1f
                        dragInProgress = scale <= MaxScaleForDismiss
                    },
                    onVerticalDrag = { change, amount ->
                        if (!dragInProgress) return@detectVerticalDragGestures
                        // 消费拖动，避免分页与缩放手势重复处理。
                        change.consume()
                        val nextOffsetY = dragOffsetY + amount
                        if (nextOffsetY <= 0f) {
                            // 向上拖动不跟随，位移回到初始状态。
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                            return@detectVerticalDragGestures
                        }
                        // 横向跟随手指，与纵向位移共同构成拖拽位移。
                        dragOffsetX = change.position.x - dragStartX
                        dragOffsetY = nextOffsetY
                    },
                    onDragEnd = {
                        if (!dragInProgress) return@detectVerticalDragGestures
                        // 缩小到阈值以内视为下拉关闭：共享元素从松手位置回到来源。
                        if (dragScale(dragOffsetY, containerHeight) < CloseScaleThreshold) {
                            onClose()
                            return@detectVerticalDragGestures
                        }
                        dragInProgress = false
                        resetDrag()
                    },
                    onDragCancel = {
                        if (!dragInProgress) return@detectVerticalDragGestures
                        dragInProgress = false
                        resetDrag()
                    },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // 位移与缩放只在绘制阶段读取，拖动过程中不触发布局与重组。
                    translationX = dragOffsetX
                    translationY = dragOffsetY
                    val scale = dragScale(dragOffsetY, containerHeight)
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            ImagePager(
                modifier = Modifier.fillMaxSize(),
                pagerState = pagerState,
                itemSpacing = 0.dp,
                // 单击任意位置关闭查看页，与系统返回手势保持同一种退出方式。
                detectGesture = PagerGestureScope(onTap = onClose),
                processor = processor,
                imageLoader = { page ->
                    previewImageModel(
                        location = images[page],
                        // 仅当前页参与配对，避免预加载的相邻图片同时飞回缩略图。
                        sharedElementKey = sharedElementKeyPrefix?.takeIf { page == pagerState.currentPage }
                            ?.let { imagePreviewSharedElementKey(it, page) },
                    )
                },
            )
        }
        ImageViewerOverlay(
            pagerState = pagerState,
            pageCount = images.size,
            contentPadding = contentPadding,
            // 下拉过程中悬浮控件与图片同步淡出。
            alphaProvider = { dragScale(dragOffsetY, containerHeight) },
            onClose = onClose,
        )
    }
}

/**
 * 顶部悬浮控件。
 *
 * 渐隐遮罩保证返回入口与页码在任意图片上可读，安全区内边距只作用于控件本身。
 *
 * @param pagerState 分页状态，页码从图片分页自身读取
 * @param pageCount 图片总数
 * @param contentPadding 页面安全区内边距
 * @param alphaProvider 控件透明度，下拉关闭时随之淡出
 * @param onClose 关闭查看页回调
 * @author Joker.X
 */
@Composable
private fun ImageViewerOverlay(
    pagerState: ZoomablePagerState,
    pageCount: Int,
    contentPadding: PaddingValues,
    alphaProvider: () -> Float,
    onClose: () -> Unit,
) {
    // 当前页码：只驱动页码指示，翻页时仅重组悬浮控件。
    val currentPage = pagerState.currentPage

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = alphaProvider() },
    ) {
        // 顶部渐隐遮罩跟随安全区高度，避免状态栏区域出现硬边。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(OverlayScrimHeight)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(OverlayScrimTop, Color.Transparent),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(
                    start = SpaceHorizontalSmall,
                    end = SpaceHorizontalSmall,
                    top = SpaceVerticalXSmall,
                    bottom = SpaceVerticalXSmall,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(
                tint = AppColors.onMediaOverlay,
                onClick = onClose,
            )
            Spacer(modifier = Modifier.weight(1f))
            // 多图时展示当前页码，单图不占用顶部空间。
            if (pageCount > 1) {
                AppText(
                    modifier = Modifier.padding(end = SpaceHorizontalSmall),
                    text = stringResource(
                        R.string.image_viewer_counter,
                        currentPage + 1,
                        pageCount,
                    ),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onMediaOverlay,
                )
            }
        }
    }
}

/**
 * 图片地址失效内容。
 *
 * 进程内暂存的图片地址被释放后展示提示，返回入口保持与正常状态下一致的位置。
 *
 * @param contentPadding 页面安全区内边距
 * @param onClose 关闭查看页回调
 * @author Joker.X
 */
@Composable
private fun ImageViewerUnavailableContent(
    contentPadding: PaddingValues,
    onClose: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        AppText(
            modifier = Modifier.align(Alignment.Center),
            text = stringResource(R.string.image_viewer_unavailable),
            level = AppTextLevel.BODY,
            color = AppColors.onMediaOverlay,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(
                    start = SpaceHorizontalSmall,
                    end = SpaceHorizontalSmall,
                    top = SpaceVerticalXSmall,
                    bottom = SpaceVerticalXSmall,
                ),
        ) {
            BackButton(
                tint = AppColors.onMediaOverlay,
                onClick = onClose,
            )
        }
    }
}

/**
 * 解析单页图片的展示模型。
 *
 * data URL 走本地位图缓存，其余地址交给图片加载器；加载中返回空模型由分页组件展示占位，
 * 失败时返回可直接渲染的错误内容。
 *
 * @param location 图片地址
 * @param sharedElementKey 共享元素键，为空时不参与过渡
 * @return 展示模型与图片尺寸，两者都为空表示图片尚未可展示
 * @author Joker.X
 */
@Composable
private fun previewImageModel(
    location: String,
    sharedElementKey: String?,
): Pair<Any?, Size?> {
    if (isDataUrlImage(location)) {
        return when (val state = rememberInlineImage(location)) {
            InlineImageState.Loading -> null to null
            InlineImageState.Failed -> AnyComposable { ImageViewerFailureContent() } to null
            is InlineImageState.Loaded -> {
                val bitmap = state.bitmap
                ViewerImageModel(
                    content = bitmap,
                    sharedElementKey = sharedElementKey,
                ) to Size(
                    width = bitmap.width.toFloat(),
                    height = bitmap.height.toFloat(),
                )
            }
        }
    }

    val context = LocalContext.current
    // 解码尺寸按长边收敛，避免全屏查看大图时占用过多内存。
    val request = remember(location) {
        ImageRequest.Builder(context)
            .data(location)
            .size(ImageDecodeMaxSize)
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(model = request)
    return when (painter.state) {
        is AsyncImagePainter.State.Error -> AnyComposable { ImageViewerFailureContent() } to null
        is AsyncImagePainter.State.Success -> {
            val size = painter.intrinsicSize
            // 尺寸缺失时无法计算缩放基准，按加载失败展示。
            if (size.isSpecified) {
                ViewerImageModel(
                    content = painter,
                    sharedElementKey = sharedElementKey,
                ) to size
            } else {
                AnyComposable { ImageViewerFailureContent() } to null
            }
        }

        else -> null to null
    }
}

/**
 * 查看页单张图片的展示模型。
 *
 * @param content 图片内容，位图或图片画笔
 * @param sharedElementKey 共享元素键，为空时不参与过渡
 * @author Joker.X
 */
private data class ViewerImageModel(
    val content: Any,
    val sharedElementKey: String?,
)

/**
 * 查看页图片绘制。
 *
 * 图片铺满可缩放内容区；缩略图与查看页共享元素键一致时，导航切换期间由外层过渡接管。
 *
 * @param model 单张图片展示模型
 * @author Joker.X
 */
@Composable
private fun ViewerImageContent(model: ViewerImageModel) {
    // 共享元素作用域由导航宿主与导航条目提供，缺失时按普通图片绘制。
    val modifier = Modifier
        .fillMaxSize()
        .sharedElementImage(
            key = model.sharedElementKey,
        )
    when (val content = model.content) {
        is ImageBitmap -> Image(
            bitmap = content,
            contentDescription = null,
            modifier = modifier,
        )

        is Painter -> Image(
            painter = content,
            contentDescription = null,
            modifier = modifier,
        )
    }
}

/**
 * 图片加载失败内容。
 *
 * @author Joker.X
 */
@Composable
private fun ImageViewerFailureContent() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = stringResource(R.string.image_viewer_load_failed),
            level = AppTextLevel.BODY,
            color = AppColors.onMediaOverlay,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 图片查看页的系统栏图标外观。
 *
 * 查看页整屏深色，系统栏图标固定使用浅色；离开页面后按当前主题恢复。
 *
 * @author Joker.X
 */
@Composable
private fun ImageViewerSystemBarEffect() {
    val view = LocalView.current
    // 当前主题明暗，用于恢复系统栏图标外观。
    val isDarkTheme = isInDarkTheme()
    DisposableEffect(view, isDarkTheme) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !isDarkTheme
            controller?.isAppearanceLightNavigationBars = !isDarkTheme
        }
    }
}

/**
 * 从组合上下文中查找宿主 Activity。
 *
 * @return 宿主 Activity，预览等无窗口环境返回 null
 * @author Joker.X
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 计算下拉缩放比例。
 *
 * 与 scale 库的下拉预览一致：位移越大缩放越小，同一比例同时驱动图片缩放、
 * 悬浮控件淡出与关闭判定。
 *
 * @param offsetY 下拉位移像素
 * @param containerHeight 页面高度像素
 * @return 1 表示未下拉，越小表示拖得越远；页面高度未知时为 1
 * @author Joker.X
 */
private fun dragScale(offsetY: Float, containerHeight: Int): Float =
    if (containerHeight > 0) {
        ((containerHeight - abs(offsetY)) / containerHeight).coerceIn(MinDragScale, 1f)
    } else {
        1f
    }

/** 顶部遮罩起始颜色，保证悬浮控件在亮色图片上可读。 */
private val OverlayScrimTop = Color.Black.copy(alpha = 0.45f)

/** 顶部遮罩高度，覆盖状态栏与返回入口。 */
private val OverlayScrimHeight = 120.dp

/** 下拉时的最小缩放比例，位移超过页面高度的一半即到达下限。 */
private const val MinDragScale = 0.5f

/** 关闭阈值：缩放到该比例以内松手即关闭，与 scale 库的下拉预览一致。 */
private const val CloseScaleThreshold = 0.9f

/** 回弹动画时长（毫秒）。 */
private const val DragSettleMillis = 200

/** 允许下拉关闭的最大缩放比例，放大后纵向拖动改为平移图片。 */
private const val MaxScaleForDismiss = 1.02f

/** 预览用 1×1 透明 PNG 的 data URL。 */
private const val PreviewImageDataUrl =
    "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="

/**
 * 图片查看页浅色预览。
 *
 * 查看页固定深色底，预览直接渲染内联图片以覆盖解码与分页链路。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun ImageViewerScreenPreview() {
    AppTheme {
        ImageViewerScreen(images = listOf(PreviewImageDataUrl))
    }
}

/**
 * 图片查看页深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun ImageViewerScreenDarkPreview() {
    AppTheme(darkTheme = true) {
        ImageViewerScreen(images = listOf(PreviewImageDataUrl))
    }
}

/**
 * 图片地址失效态预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun ImageViewerUnavailablePreview() {
    AppTheme {
        ImageViewerScreen(uiState = ImageViewerUiState.Empty)
    }
}
