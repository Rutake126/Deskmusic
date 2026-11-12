package com.deckmusic.app.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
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
import kotlin.math.sqrt

/**
 * 专辑封面调色器数据载体，记录候选色、面积占比与回退标记。
 */
data class ArtworkPalette(
    val sourceColor: Color,
    val populationRatio: Float,
    val isFallback: Boolean,
)

/**
 * Apple Music 风格专辑封面沉浸式背景取色与色彩调和系统。
 *
 * 核心特征与调和规范：
 * 1. 从封面中提取画面整体基调，而非小面积高频亮色/衣服/Logo。
 * 2. 候选色采样与过滤：过滤纯黑、纯白、透明与极端饱和噪点，结合面积开方与明度/饱和度区间综合评分。
 * 3. 若前序候选得分差距在 8% 以内，优先选取更低饱和度的候选以更平稳铺满整页。
 * 4. 颜色空间约束：深色沉浸背景约束 L 在 18%~30%，S 在 18%~48%，对暖黄、草绿、艳红实施额外降饱和防刺眼。
 * 5. 前景色系统统一：文本、进度条、播放按钮共享同一前景色，通过 alpha 区分层级。
 * 6. 多级缓存（LRU 60条）与算法版本控制 (Schema v2)，异步计算不阻塞主线程与音频播放。
 */
object PlayerThemeGenerator {

    private const val TAG = "PlayerTheme"
    private const val SCHEMA_VERSION = "v2"

    @Volatile
    var isDebugLoggingEnabled: Boolean = false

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

    private val themeCache = SimpleLruCache<String, PlayerDynamicTheme>(60)

    fun clearCache() {
        themeCache.clear()
    }

    @VisibleForTesting
    fun buildCacheKey(key: String): String = "$SCHEMA_VERSION:$key"

    @VisibleForTesting
    fun getCachedTheme(key: String): PlayerDynamicTheme? = themeCache.get(buildCacheKey(key))

    @VisibleForTesting
    fun putCachedTheme(key: String, theme: PlayerDynamicTheme) {
        themeCache.put(buildCacheKey(key), theme)
    }

    /**
     * 候选色过滤规则：
     * 过滤极小面积 (<2.5%)、极端黑白以及高亮荧光点。
     */
    fun isUsableCandidate(hsl: FloatArray, populationRatio: Float): Boolean {
        val saturation = hsl[1]
        val lightness = hsl[2]

        return populationRatio >= 0.025f &&
            lightness in 0.08f..0.90f &&
            !(saturation > 0.92f && lightness > 0.72f) &&
            !(saturation < 0.02f && lightness > 0.94f)
    }

    /**
     * 候选色多维度评分：
     * score = 0.55 * populationScore + 0.20 * usableLightnessScore + 0.15 * moderateSaturationScore + 0.10 * neutralStabilityScore
     */
    fun scoreCandidate(hsl: FloatArray, populationRatio: Float): Float {
        val saturation = hsl[1]
        val lightness = hsl[2]

        // populationScore: populationRatio 开平方，防止大面积单一纯色绝对碾压其它有氛围感的候选
        val populationScore = sqrt(populationRatio.coerceIn(0f, 1f))

        // usableLightnessScore: HSL lightness 在 0.20~0.72 时最高
        val usableLightnessScore = when {
            lightness in 0.20f..0.72f -> 1.0f
            lightness < 0.20f -> (lightness / 0.20f).coerceIn(0.1f, 1.0f)
            else -> ((1.0f - lightness) / 0.28f).coerceIn(0.1f, 1.0f)
        }

        // moderateSaturationScore: 饱和度在 0.12~0.68 时最高，避免荧光色铺满背景
        val moderateSaturationScore = when {
            saturation in 0.12f..0.68f -> 1.0f
            saturation < 0.12f -> (saturation / 0.12f).coerceIn(0.2f, 1.0f)
            else -> ((1.0f - saturation) / 0.32f).coerceIn(0.1f, 1.0f)
        }

        // neutralStabilityScore: 过于接近纯灰色时适当减分，但不直接淘汰
        val neutralStabilityScore = if (saturation < 0.05f) 0.50f else 1.0f

        return 0.55f * populationScore +
            0.20f * usableLightnessScore +
            0.15f * moderateSaturationScore +
            0.10f * neutralStabilityScore
    }

    private data class ScoredCandidate(
        val rgb: Int,
        val hsl: FloatArray,
        val populationRatio: Float,
        val score: Float,
    )

    /**
     * 候选色采样决选：
     * 在可用候选色中根据综合评分决选，若多候选得分差距在 8% 以内，优先挑选更低饱和度的候选。
     */
    @VisibleForTesting
    fun selectBestCandidate(candidates: List<Pair<Int, Pair<FloatArray, Float>>>): ArtworkPalette {
        if (candidates.isEmpty()) {
            return ArtworkPalette(
                sourceColor = Color(0xFF1E242B),
                populationRatio = 1f,
                isFallback = true,
            )
        }

        val usable = candidates.filter { isUsableCandidate(it.second.first, it.second.second) }
        val pool = if (usable.isNotEmpty()) usable else candidates
        val isFallback = usable.isEmpty()

        val scored = pool.map { (rgb, pair) ->
            val hsl = pair.first
            val ratio = pair.second
            ScoredCandidate(
                rgb = rgb,
                hsl = hsl,
                populationRatio = ratio,
                score = scoreCandidate(hsl, ratio),
            )
        }.sortedByDescending { it.score }

        val best = scored.first()
        // 若最高分候选与后续候选得分差距小于 8%，优先选择较低饱和度的候选色，使铺满整页的视觉体验更克制沉稳
        val topCandidates = scored.filter {
            (best.score - it.score) / best.score.coerceAtLeast(0.001f) <= 0.08f
        }
        val chosen = topCandidates.minByOrNull { it.hsl[1] } ?: best

        return ArtworkPalette(
            sourceColor = Color(chosen.rgb),
            populationRatio = chosen.populationRatio,
            isFallback = isFallback,
        )
    }

    /**
     * 从给定的 [Bitmap] 分析提取 [PlayerDynamicTheme]。
     */
    fun extractThemeFromBitmap(bitmap: Bitmap): PlayerDynamicTheme {
        val palette = Palette.from(bitmap)
            .maximumColorCount(20)
            .resizeBitmapArea(64 * 64)
            .generate()

        val swatches = palette.swatches
        if (swatches.isEmpty()) {
            val dominant = palette.dominantSwatch?.let { Color(it.rgb) }
            return if (dominant != null) {
                createThemeFromColor(dominant)
            } else {
                PlayerDynamicTheme.DarkDefault
            }
        }

        val totalPopulation = swatches.sumOf { it.population }.toFloat().coerceAtLeast(1f)
        val candidates = swatches.map { swatch ->
            swatch.rgb to Pair(swatch.hsl, swatch.population / totalPopulation)
        }

        val chosenArtwork = selectBestCandidate(candidates)

        if (isDebugLoggingEnabled) {
            Log.d(
                TAG,
                "extractTheme: chosenColor=${chosenArtwork.sourceColor}, ratio=${chosenArtwork.populationRatio}, fallback=${chosenArtwork.isFallback}",
            )
        }

        return createThemeFromColor(chosenArtwork.sourceColor)
    }

    /**
     * 将原始提取颜色按照 Apple Music 规范调和为受控、低对比度的环境色动态主题。
     */
    fun createThemeFromColor(rawColor: Color): PlayerDynamicTheme {
        val hsl = FloatArray(3)
        colorToHsl(rawColor.red, rawColor.green, rawColor.blue, hsl)

        val h = hsl[0]
        val rawS = hsl[1]
        val rawL = hsl[2]

        // 默认深色沉浸式全屏播放器背景；针对明度极高且相对亮度极高的浅色/纯白封面提供浅色主题
        val isDarkBackground = rawL < 0.85f || rawColor.luminance() < 0.80f

        return if (isDarkBackground) {
            // 特殊色调区间约束（防荧光与刺眼）：
            // 暖黄/橙 (35°~65°): 降低饱和度并压暗
            // 绿色 (75°~165°): 限制亮度与饱和度，偏向森林绿/鼠尾草绿
            // 红色 (0°~25° 或 345°~360°): 明显压暗并去饱和
            // 蓝色/紫色 (180°~290°): 保证白色文字对比度
            val sCoerceMax = when {
                h in 35f..65f -> 0.38f
                h in 75f..165f -> 0.36f
                h in 0f..25f || h in 345f..360f -> 0.35f
                h in 180f..290f -> 0.48f
                else -> 0.44f
            }
            val lCoerceMax = when {
                h in 35f..65f -> 0.24f
                h in 75f..165f -> 0.26f
                h in 0f..25f || h in 345f..360f -> 0.22f
                else -> 0.30f
            }

            val s = if (rawS < 0.04f) {
                // 近纯黑白/中性灰封面
                (rawS * 0.55f).coerceIn(0.02f, 0.08f)
            } else {
                (rawS * 0.55f).coerceIn(0.18f, sCoerceMax)
            }

            val l = (rawL * 0.58f + 0.04f).coerceIn(0.18f, lCoerceMax)

            // 同色相微弱渐变：smallHueShift <= 6°，避免产生明显双色脱节
            val smallHueShift = 3.0f
            val bgTop = hslToColor(h, s, l)
            val bgBottom = hslToColor((h + smallHueShift) % 360f, s * 0.90f, (l - 0.06f).coerceIn(0.10f, 0.24f))
            val surface = hslToColor(h, s * 0.80f, (l + 0.04f).coerceAtMost(0.28f))

            // 环境光晕与强调色（Accent 约束在 L = 0.72~0.94, S = 0.08~0.35，高亮透气）
            val ambientGlow = hslToColor(h, (s * 1.15f).coerceIn(0.25f, 0.50f), (l + 0.08f).coerceIn(0.20f, 0.32f)).copy(alpha = 0.10f)
            val accent = hslToColor(h, (s * 0.90f).coerceIn(0.08f, 0.35f), 0.82f.coerceIn(0.72f, 0.94f))

            if (isDebugLoggingEnabled) {
                Log.d(TAG, "createTheme(Dark): raw=$rawColor, top=$bgTop, bottom=$bgBottom, accent=$accent")
            }

            PlayerDynamicTheme(
                backgroundTop = bgTop,
                backgroundBottom = bgBottom,
                ambientGlow = ambientGlow,
                surface = surface,
                accent = accent,
                onAccent = Color.White,
                textPrimary = Color.White,
                textSecondary = Color.White.copy(alpha = 0.72f),
                textTertiary = Color.White.copy(alpha = 0.45f),
                controlTint = Color.White,
                progressTrack = Color.White.copy(alpha = 0.28f),
                progressActive = Color.White,
                playButtonContainer = Color.White,
                playButtonIcon = Color(0xFF171D18),
                isDark = true,
                backgroundScrim = Color.Black.copy(alpha = 0.35f),
                statusBarColor = Color.Transparent,
                navigationBarColor = Color.Transparent,
                contentContrast = 1.0f,
            )
        } else {
            // 浅色主题（高亮通透，统一深色前景色）
            val s = (rawS * 0.50f).coerceIn(0.08f, 0.30f)
            val bgTopL = 0.88f.coerceIn(0.84f, 0.92f)
            val bgBottomL = 0.94f.coerceIn(0.92f, 0.97f)

            val bgTop = hslToColor(h, s * 0.92f, bgTopL)
            val bgBottom = hslToColor((h + 2.0f) % 360f, s * 0.82f, bgBottomL)
            val surface = hslToColor(h, s * 0.85f, 0.86f)

            val accentS = s.coerceIn(0.30f, 0.65f)
            val accentL = 0.35f
            val accentColor = hslToColor(h, accentS, accentL)

            val ambientGlow = hslToColor(h, (s * 1.30f).coerceIn(0.20f, 0.50f), 0.76f).copy(alpha = 0.12f)
            val darkText = Color(0xFF171D18)

            if (isDebugLoggingEnabled) {
                Log.d(TAG, "createTheme(Light): raw=$rawColor, top=$bgTop, bottom=$bgBottom, accent=$accentColor")
            }

            PlayerDynamicTheme(
                backgroundTop = bgTop,
                backgroundBottom = bgBottom,
                ambientGlow = ambientGlow,
                surface = surface,
                accent = accentColor,
                onAccent = Color.White,
                textPrimary = darkText,
                textSecondary = darkText.copy(alpha = 0.72f),
                textTertiary = darkText.copy(alpha = 0.45f),
                controlTint = darkText,
                progressTrack = darkText.copy(alpha = 0.22f),
                progressActive = accentColor,
                playButtonContainer = accentColor,
                playButtonIcon = Color.White,
                isDark = false,
                backgroundScrim = Color.White.copy(alpha = 0.35f),
                statusBarColor = Color.Transparent,
                navigationBarColor = Color.Transparent,
                contentContrast = 1.0f,
            )
        }
    }

    /**
     * 异步从 URI 读取并生成动态主题（带有 LRU 缓存与版本隔离）。
     */
    suspend fun generateTheme(context: Context, uri: Uri): PlayerDynamicTheme? = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        val cacheKey = buildCacheKey(uriString)
        themeCache.get(cacheKey)?.let { return@withContext it }

        try {
            val decodeOptions = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = when (uri.scheme?.lowercase()) {
                "http", "https" -> {
                    val conn = (java.net.URL(uriString).openConnection() as java.net.HttpURLConnection).apply {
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
 * - 切换歌曲中：在新封面加载与解码期间持续保持旧主题，不突变、不闪黑闪白。
 * - 缓存命中时：首帧直接返回缓存主题。
 * - 无封面或解析失败：返回 [PlayerDynamicTheme.DarkDefault]（全屏播放器暗色沉浸基础主题）。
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

    LaunchedEffect(albumArtUri) {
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
        if (newTheme != null) {
            currentTargetTheme = newTheme
        }
    }

    return animatePlayerDynamicTheme(targetTheme = currentTargetTheme, durationMillis = 420)
}
