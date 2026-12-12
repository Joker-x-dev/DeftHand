package com.joker.defthand.feature.ai.impl.markdown

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.ratex.DisplayItem
import io.ratex.DisplayList
import io.ratex.RaTeXColor
import io.ratex.RaTeXEngine
import io.ratex.RaTeXException
import io.ratex.RaTeXFontLoader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.component.message

internal fun interface MathLayoutEngine {
    fun layout(latex: String, displayMode: Boolean): DisplayList?
}

/**
 * RaTeX 原生排版桥接。
 *
 * 传入全透明色作为默认颜色哨兵（a == 0f），使解析产出的 [DisplayList] 只与公式文本和
 * displayMode 相关，可跨深浅色主题直接缓存复用；绘制前再将哨兵颜色绑定为当前上下文墨色，
 * 同时保留公式内显式 \color 指定的颜色。
 *
 * 来源：参考 Eta 仓库 aaec952 feat(markdown) 提交（MIT 许可，作者 erweixin）。
 *
 * @author Joker.X
 */
internal object RaTeXMathLayoutEngine : MathLayoutEngine {
    private const val SENTINEL_TRANSPARENT_ARGB = 0
    private val nativeUnavailable = AtomicBoolean(false)

    override fun layout(latex: String, displayMode: Boolean): DisplayList? {
        val normalized = latex.trim()
        if (normalized.isEmpty() || '\u0000' in normalized || nativeUnavailable.get()) return null
        return try {
            RaTeXEngine.parseBlocking(
                latex = normalized,
                displayMode = displayMode,
                color = SENTINEL_TRANSPARENT_ARGB,
            )
        } catch (_: RaTeXException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (error: LinkageError) {
            if (nativeUnavailable.compareAndSet(false, true)) {
                android.util.Log.w("RaTeXMath", "RaTeX 原生引擎不可用: " + error.message)
            }
            null
        }
    }
}

/**
 * 全局共享的公式布局缓存。
 *
 * @author Joker.X
 */
internal val markdownMathLayoutCache = MarkdownMathLayoutCache()

/**
 * 进程内有界公式布局缓存。
 *
 * @author Joker.X
 */
internal class MarkdownMathLayoutCache(
    private val engine: MathLayoutEngine = RaTeXMathLayoutEngine,
    private val maxEntries: Int = 256,
    private val maxCacheableChars: Int = 4_096,
) {
    init {
        require(maxEntries > 0 && maxCacheableChars > 0)
    }

    private data class Key(val latex: String, val displayMode: Boolean)

    private sealed interface Entry {
        data class Hit(val displayList: DisplayList) : Entry
        data object Miss : Entry
    }

    private val lock = Any()
    private val map = object : LinkedHashMap<Key, Entry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>?): Boolean =
            size > maxEntries
    }

    fun layout(latex: String, displayMode: Boolean): DisplayList? {
        val trimmed = latex.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.length > maxCacheableChars) {
            return engine.layout(trimmed, displayMode)
        }
        val key = Key(trimmed, displayMode)
        synchronized(lock) {
            when (val cached = map[key]) {
                is Entry.Hit -> return cached.displayList
                Entry.Miss -> return null
                null -> Unit
            }
        }
        val computed = engine.layout(trimmed, displayMode)
        val entry = if (computed != null) Entry.Hit(computed) else Entry.Miss
        synchronized(lock) {
            map[key] = entry
        }
        return computed
    }
}

/**
 * 将 [DisplayList] 中的哨兵颜色替换为指定墨色。
 *
 * @author Joker.X
 */
internal fun DisplayList.bindDefaultColor(defaultColor: Color): DisplayList {
    if (items.isEmpty()) return this
    val fallback = RaTeXColor(
        r = defaultColor.red,
        g = defaultColor.green,
        b = defaultColor.blue,
        a = defaultColor.alpha,
    )
    val mapped = items.map { item ->
        when (item) {
            is DisplayItem.GlyphPath -> item.copy(color = item.color.resolveWith(fallback))
            is DisplayItem.Line -> item.copy(color = item.color.resolveWith(fallback))
            is DisplayItem.Rect -> item.copy(color = item.color.resolveWith(fallback))
            is DisplayItem.Path -> item.copy(color = item.color.resolveWith(fallback))
        }
    }
    return copy(items = mapped)
}

private fun RaTeXColor.resolveWith(fallback: RaTeXColor): RaTeXColor = when {
    a <= 0f -> fallback
    fallback.a >= 0.999f -> this
    else -> copy(a = (a * fallback.a).coerceIn(0f, 1f))
}

/**
 * RaTeX 字体注册表。
 *
 * 在应用启动时加载 AAR 自带的 KaTeX 字体，并补齐 Caligraphic-Bold 字体映射。
 * 字体通过 [RaTeXFontLoader.ensureLoaded] 从 assets 目录加载。
 *
 * @author Joker.X
 */
internal object RaTeXFontRegistry {
    private const val ASSET_FONT_DIR = "fonts"
    private val SUPPLEMENTAL_FONTS = listOf(
        "Caligraphic-Bold" to "KaTeX_Caligraphic-Bold.ttf",
    )

    private val loaded = AtomicBoolean(false)
    private val loadLock = Any()
    private val supplementalCache = ConcurrentHashMap<String, android.graphics.Typeface>()
    private val readyState = mutableStateOf(false)

    /**
     * 在 Compose 组合中确保字体已加载。
     *
     * @return 字体是否已就绪
     * @author Joker.X
     */
    @Composable
    fun rememberFontsReady(): Boolean {
        val ready = readyState.value
        if (ready) return true
        val appContext = LocalContext.current.applicationContext
        LaunchedEffect(appContext) {
            withContext(Dispatchers.IO) {
                ensureLoadedBlocking(appContext)
            }
        }
        return ready
    }

    /**
     * 阻塞式加载字体（在 IO 线程调用）。
     *
     * @param context 应用上下文
     * @author Joker.X
     */
    fun ensureLoadedBlocking(context: Context) {
        if (loaded.get()) return
        synchronized(loadLock) {
            if (loaded.get()) return
            val appContext = context.applicationContext ?: context
            RaTeXFontLoader.ensureLoaded(appContext, ASSET_FONT_DIR)
            for ((fontId, fileName) in SUPPLEMENTAL_FONTS) {
                runCatching {
                    android.graphics.Typeface.createFromAsset(appContext.assets, ASSET_FONT_DIR + "/" + fileName)
                }.getOrNull()?.let { typeface ->
                    supplementalCache[fontId] = typeface
                }
            }
            loaded.set(true)
            readyState.value = true
        }
    }

    /**
     * 解析字体：优先使用 RaTeX 内置映射，回落到补充字体，最终回落系统默认。
     *
     * @param fontId 字体标识
     * @return Typeface 实例
     * @author Joker.X
     */
    fun resolveTypeface(fontId: String): android.graphics.Typeface =
        RaTeXFontLoader.getTypeface(fontId)
            ?: supplementalCache[fontId]
            ?: android.graphics.Typeface.DEFAULT
}
