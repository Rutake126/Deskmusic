package com.deckmusic.app.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * 专辑封面动态主题生成器与色彩调和算法。
 *
 * 遵循 Sony Music 配色理念与极简主义设计规范：
 * 1. 在后台 IO 线程对专辑缩略图（64x64 采样）进行色彩分析，不阻塞 UI 与音频播放。
 * 2. 以画面面积占比 (Population) 为最高权重选择专辑主体色，过滤极端极黑极白与零星小杂点。
 * 3. 提取候选色彩后，在 HSL 空间中调和出具有强烈氛围感的微弱渐变背景、柔和环境光晕与高对比度控制控件。
 * 4. 内置 LRU 缓存，重复播放时瞬时返回；新封面加载中平滑保持旧主题，异常时回退至默认鼠尾绿主题。
 */
object PlayerThemeGenerator {

    private class SimpleLruCache<K, V>(private val maxSize: Int) {
        private val map = object : LinkedHashMap<K, V>(maxSize, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean {
                return size > maxSize
            }
        }

        @Synchronized
        fun get(key: K): V? = map[key]

        @Synchronized
        fun put(key: K, value: V) {
            map[key] = value
        }

        @Synchronized
        fun clear() {
            map.clear()
        }
    }

    private val themeCache = SimpleLruCache<String, PlayerDynamicTheme>(40)

    fun clearCache() {
        themeCache.clear()
    }

    @VisibleForTesting
    fun getCachedTheme(key: String): PlayerDynamicTheme? = themeCache.get(key)

    @VisibleForTesting
    fun putCachedTheme(key: String, theme: PlayerDynamicTheme) {
        themeCache.put(key, theme)
    }

    /**
     * 从给定的 [Bitmap] 分析提取 [PlayerDynamicTheme]。
     */
    fun extractThemeFromBitmap(bitmap: Bitmap): PlayerDynamicTheme {
        val palette = Palette.from(bitmap)
            .maximumColorCount(24)
            .resizeBitmapArea(64 * 64)
            .generate()

        val swatches = palette.swatches
        if (swatches.isEmpty()) {
            return palette.dominantSwatch?.let { createThemeFromColor(Color(it.rgb)) } ?: PlayerDynamicTheme.Default
        }

        val totalPopulation = swatches.sumOf { it.population }.toFloat().coerceAtLeast(1f)

        // 面积加权综合评分：以像素覆盖面积 (Population) 为主，过滤极端纯黑/纯白与微小色点
        val chosenSwatch = swatches.maxByOrNull { swatch ->
            val hsl = swatch.hsl
            val s = hsl[1]
            val l = hsl[2]
            val popRatio = swatch.population / totalPopulation

            val lightnessScore = when {
                l < 0.05f -> 0.15f
                l > 0.95f -> 0.20f
                l in 0.12f..0.80f -> 1.0f
                else -> 0.60f
            }

            val saturationScore = when {
                s < 0.04f -> 0.50f
                s in 0.12f..0.85f -> 1.0f
                else -> 0.70f
            }

            // 面积占比权重占 75%，确保选出封面的主体基调（例如大面积青绿/黛蓝），而不是零星红花杂点
            popRatio * 0.75f + lightnessScore * 0.15f + saturationScore * 0.10f
        } ?: palette.dominantSwatch ?: swatches.first()

        val rawColor = Color(chosenSwatch.rgb)
        return createThemeFromColor(rawColor)
    }

    /**
     * 将原始提取颜色转换为符合大面积 UI 适配的柔和动态主题。
     */
    fun createThemeFromColor(rawColor: Color): PlayerDynamicTheme {
        val hsl = FloatArray(3)
        colorToHsl(rawColor.red, rawColor.green, rawColor.blue, hsl)

        val h = hsl[0]
        val rawS = hsl[1]
        val rawL = hsl[2]

        // 判断深色或浅色主题基调
        val isDarkBackground = rawL < 0.52f || (rawColor.luminance() < 0.32f)

        return if (isDarkBackground) {
            // 深色沉浸主题：严格约束背景明度 (14%~22%) 与饱和度 (18%~42%)，杜绝发白与高饱和荧光感
            val s = rawS.coerceIn(0.18f, 0.42f)
            val bgTopL = rawL.coerceIn(0.14f, 0.22f)
            val bgBottomL = (bgTopL - 0.06f).coerceIn(0.08f, 0.16f)

            val bgTop = hslToColor(h, s * 0.95f, bgTopL)
            val bgBottom = hslToColor(h, s * 0.85f, bgBottomL)
            val surface = hslToColor(h, s * 0.80f, (bgTopL + 0.04f).coerceAtMost(0.26f))

            val ambientGlow = hslToColor(h, (s * 1.15f).coerceIn(0.25f, 0.50f), (bgTopL + 0.08f).coerceIn(0.20f, 0.32f)).copy(alpha = 0.28f)

            val darkAccent = hslToColor(h, s.coerceIn(0.24f, 0.45f), 0.74f)
            val darkIconColor = hslToColor(h, s * 0.90f, 0.14f)

            PlayerDynamicTheme(
                backgroundTop = bgTop,
                backgroundBottom = bgBottom,
                ambientGlow = ambientGlow,
                surface = surface,
                accent = darkAccent,
                onAccent = darkIconColor,
                textPrimary = Color.White,
                textSecondary = Color.White.copy(alpha = 0.72f),
                textTertiary = Color.White.copy(alpha = 0.45f),
                controlTint = Color.White,
                progressTrack = Color.White.copy(alpha = 0.18f),
                progressActive = Color.White,
                playButtonContainer = Color.White,
                playButtonIcon = Color(0xFF171D18),
                isDark = true,
            )
        } else {
            // 浅色主题（通透自然、柔和留白）
            val s = rawS.coerceIn(0.12f, 0.35f)
            val bgTopL = 0.88f.coerceIn(0.84f, 0.92f)
            val bgBottomL = 0.95f.coerceIn(0.92f, 0.97f)

            val bgTop = hslToColor(h, s * 0.92f, bgTopL)
            val bgBottom = hslToColor(h, s * 0.82f, bgBottomL)
            val surface = hslToColor(h, s * 0.85f, 0.86f)

            val accentS = s.coerceIn(0.30f, 0.65f)
            val accentL = 0.32f
            val accentColor = hslToColor(h, accentS, accentL)

            val ambientGlow = hslToColor(h, (s * 1.30f).coerceIn(0.25f, 0.55f), 0.74f).copy(alpha = 0.24f)

            PlayerDynamicTheme(
                backgroundTop = bgTop,
                backgroundBottom = bgBottom,
                ambientGlow = ambientGlow,
                surface = surface,
                accent = accentColor,
                onAccent = Color.White,
                textPrimary = Color(0xFF171D18),
                textSecondary = Color(0xFF171D18).copy(alpha = 0.65f),
                textTertiary = Color(0xFF171D18).copy(alpha = 0.45f),
                controlTint = Color(0xFF171D18),
                progressTrack = Color(0xFF171D18).copy(alpha = 0.16f),
                progressActive = accentColor,
                playButtonContainer = accentColor,
                playButtonIcon = Color.White,
                isDark = false,
            )
        }
    }

    /**
     * 异步从 URI 读取并生成动态主题（带有 LRU 缓存）。
     */
    suspend fun generateTheme(context: Context, uri: Uri): PlayerDynamicTheme? = withContext(Dispatchers.IO) {
        val cacheKey = uri.toString()
        themeCache.get(cacheKey)?.let { return@withContext it }

        try {
            val decodeOptions = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = when (uri.scheme?.lowercase()) {
                "http", "https" -> {
                    val conn = (java.net.URL(uri.toString()).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 3000
                        readTimeout = 3000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "Deckmusic/0.1.0 (Android)")
                    }
                    try {
                        conn.inputStream.use { input ->
                            BitmapFactory.decodeStream(input, null, decodeOptions)
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
                "file" -> {
                    uri.path?.let { BitmapFactory.decodeFile(it, decodeOptions) }
                }
                else -> {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        BitmapFactory.decodeStream(input, null, decodeOptions)
                    }
                }
            } ?: return@withContext null

            val theme = extractThemeFromBitmap(bitmap)
            themeCache.put(cacheKey, theme)
            theme
        } catch (_: Throwable) {
            null
        }
    }

    fun colorToHsl(r: Float, g: Float, b: Float, outHsl: FloatArray) {
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val l = (max + min) / 2f
        val s = when {
            delta == 0f -> 0f
            l <= 0.5f -> delta / (max + min)
            else -> delta / (2f - max - min)
        }
        val h = when {
            delta == 0f -> 0f
            max == r -> ((g - b) / delta + (if (g < b) 6f else 0f)) * 60f
            max == g -> ((b - r) / delta + 2f) * 60f
            else -> ((r - g) / delta + 4f) * 60f
        }
        outHsl[0] = (h + 360f) % 360f
        outHsl[1] = s.coerceIn(0f, 1f)
        outHsl[2] = l.coerceIn(0f, 1f)
    }

    fun hslToColor(h: Float, s: Float, l: Float): Color {
        val normH = (h % 360f + 360f) % 360f
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((normH / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when ((normH / 60f).toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }
}

/**
 * Compose Hook：基于当前歌曲的封面 URI 响应式获取动态主题，并自动过渡。
 *
 * - 有封面且计算成功：返回计算所得的动态主题。
 * - 无封面或解析失败：返回 [PlayerDynamicTheme.Default]（稳定的鼠尾绿基础主题）。
 * - 切换歌曲加载中：保持上一次的主题直至新主题就绪，避免屏幕闪烁。
 */
@Composable
fun rememberPlayerDynamicTheme(
    albumArtUri: Uri?,
    fallbackTheme: PlayerDynamicTheme? = null,
): PlayerDynamicTheme {
    val context = LocalContext.current
    val isSystemDark = androidx.compose.material3.MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val effectiveFallback = fallbackTheme ?: if (isSystemDark) PlayerDynamicTheme.DarkDefault else PlayerDynamicTheme.Default
    var currentTargetTheme by remember(effectiveFallback) { mutableStateOf(effectiveFallback) }

    LaunchedEffect(albumArtUri, effectiveFallback) {
        if (albumArtUri == null) {
            currentTargetTheme = effectiveFallback
            return@LaunchedEffect
        }

        val cached = PlayerThemeGenerator.getCachedTheme(albumArtUri.toString())
        if (cached != null) {
            currentTargetTheme = cached
            return@LaunchedEffect
        }

        val newTheme = PlayerThemeGenerator.generateTheme(context, albumArtUri)
        currentTargetTheme = newTheme ?: effectiveFallback
    }

    return animatePlayerDynamicTheme(targetTheme = currentTargetTheme)
}
