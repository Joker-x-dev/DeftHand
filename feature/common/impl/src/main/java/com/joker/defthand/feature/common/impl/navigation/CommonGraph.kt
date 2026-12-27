package com.joker.defthand.feature.common.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.core.navigation.AppPageTransition
import com.joker.defthand.feature.common.api.image.ImageViewerPayloads
import com.joker.defthand.feature.common.api.image.imagePreviewSharedElementKey
import com.joker.defthand.feature.common.api.navigation.CommonRoutes
import com.joker.defthand.feature.common.impl.view.AboutRoute
import com.joker.defthand.feature.common.impl.view.ImageViewerRoute
import com.joker.defthand.feature.common.impl.view.LegalDocRoute

/**
 * Common 功能域导航图。
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.commonGraph() {
    entry<CommonRoutes.About> {
        AboutRoute()
    }
    entry<CommonRoutes.LegalDoc> { navKey ->
        LegalDocRoute(navKey = navKey)
    }
    entry<CommonRoutes.ImageViewer>(
        metadata = { key ->
            val request = ImageViewerPayloads.find(key.token)
            val source = request?.sharedElementKeyPrefix?.let { prefix ->
                imagePreviewSharedElementKey(prefix, request.initialIndex)
            }
            when {
                source == null -> AppPageTransition.Fade.metadata()
                request.zoomFromThumbnail -> AppPageTransition.Zoom.metadata(source)
                else -> AppPageTransition.ContainerTransform.metadata(source)
            }
        },
    ) { navKey ->
        ImageViewerRoute(navKey = navKey)
    }
}
