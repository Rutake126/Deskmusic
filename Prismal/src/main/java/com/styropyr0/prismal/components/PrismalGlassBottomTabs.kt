package com.styropyr0.prismal.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlass
import com.styropyr0.prismal.PrismalGlassPipeline
import com.styropyr0.prismal.depth.PrismalDepthShadow
import com.styropyr0.prismal.drawPrismalGlass
import com.styropyr0.prismal.effects.applyPrismalGlassEffects
import com.styropyr0.prismal.effects.prismalLens
import com.styropyr0.prismal.interactive.LocalPrismalHapticFeedback
import com.styropyr0.prismal.interactive.PrismalPressRipple
import com.styropyr0.prismal.interactive.PrismalSpringMotion
import com.styropyr0.prismal.shapes.PrismalCapsule
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalMergedSource
import com.styropyr0.prismal.sources.rememberPrismalWrappedSource
import com.styropyr0.prismal.specular.PrismalSpecular
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * 液态玻璃底部导航栏 [PrismalGlassBottomTabs]。
 *
 * 采用严格的三层渲染架构：
 * 1. [BaseNavigationLayer]: 普通可见导航栏，当前处于高亮索引 highlightedIndex 的 Tab 会自动隐藏，
 *    彻底避免与液滴层出现双重图标重叠。
 * 2. [HiddenSamplingLayer]: 完全透明但用于 GraphicsLayer 采样的 Tab 内容，由 tabsBackdrop 录制，
 *    并通过 ColorFilter.tint 将图标着色为统一的科技蓝（#1677FF）。
 * 3. [DropletLayer]: 浮动选中液滴，应用 AGSL 透镜折射 Shader、物理弹簧动画与通透水滴高光。
 */
@Composable
fun PrismalGlassBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: PrismalBackdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    adaptiveLuminance: Boolean = false,
    luminance: () -> Float = { 0.5f },
    tintDropletContent: Boolean = true,
    dropletContentTint: Color? = null,
    specular: (() -> PrismalSpecular?)? = { PrismalSpecular.Default },
    blurRadius: Dp = 6.dp,
    refractionHeight: Dp = 16.dp,
    refractionAmount: Dp = 24.dp,
    dropletBlurRadius: Dp? = null,
    dropletChromaticAberration: Float = 0.45f,
    dropletRefractionHeight: Dp = 14.dp,
    dropletRefractionAmount: Dp = 16.dp,
    pressGlow: Float = 0.65f,
    dropletContentScaleY: Float = 0.82f,
    dropletContentScaleX: Float = 0.86f,
    renderWithLowOverhead: Boolean = true,
    hapticFeedback: Boolean = LocalPrismalHapticFeedback.current,
    content: @Composable RowScope.() -> Unit
) {
    val isLightTheme = !isSystemInDarkTheme()
    // 选中的图标使用专属品牌色 tint（#0455E5）
    val effectiveDropletTint = dropletContentTint ?: Color(0xFF0455E5)
    
    // 导航栏底色：清透半透明磨砂（45% 适度透明，确保玻璃质感与适度柔和的胶囊边界）
    val containerColor = if (isLightTheme) {
        Color(0xFFFFFFFF).copy(alpha = 0.45f)
    } else {
        Color(0xFF1E1E1E).copy(alpha = 0.45f)
    }

    val tabsBackdrop = rememberPrismalGlassLayer()
    tabsBackdrop.readSamplingState()
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8.dp.toPx()) / tabsCount
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()

        val dampedDragAnimation = remember(animationScope, tabsCount, tabWidth, isLtr) {
            PrismalSpringMotion(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = DropletPressedScale,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().coerceIn(0, tabsCount - 1)
                    animateToValue(targetIndex.toFloat())
                    onTabSelected(targetIndex) // 释放后同步业务选中状态
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 300f, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    val nextValue =
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f).fastCoerceIn(
                            0f,
                            (tabsCount - 1).toFloat()
                        )
                    updateValue(nextValue)
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }

        // 同一个连续动画索引驱动所有视觉状态
        val visualIndex = dampedDragAnimation.value
        val highlightedIndex = visualIndex.fastRoundToInt().coerceIn(0, tabsCount - 1)
        val pressProgress = dampedDragAnimation.pressProgress

        val view = LocalView.current
        val currentHapticFeedback by rememberUpdatedState(hapticFeedback)
        LaunchedEffect(view) {
            snapshotFlow { highlightedIndex }
                .drop(1)
                .collect {
                    if (currentHapticFeedback) {
                        view.performHapticFeedback(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                                HapticFeedbackConstants.SEGMENT_TICK
                            else HapticFeedbackConstants.CLOCK_TICK
                        )
                    }
                }
        }

        // 外部业务 selectedTabIndex 驱动连续动画吸附
        LaunchedEffect(selectedTabIndex) {
            snapshotFlow { selectedTabIndex() }
                .collectLatest { index ->
                    if (index != dampedDragAnimation.targetValue.fastRoundToInt()) {
                        dampedDragAnimation.animateToValue(index.toFloat())
                    }
                }
        }

        val lensAvailable = PrismalGlass.pipeline == PrismalGlassPipeline.Liquid
        val dropletContentShrink = if (lensAvailable) {
            ((dropletContentScaleX + dropletContentScaleY) / 2f).fastCoerceIn(0.5f, 1f)
        } else {
            1f
        }
        val shrunkTabsBackdrop = rememberPrismalWrappedSource(tabsBackdrop) { drawTabs ->
            val progress = if (lensAvailable) pressProgress else 0f
            scale(
                scaleX = lerp(1f, dropletContentScaleX.fastCoerceIn(0f, 1f), progress),
                scaleY = lerp(1f, dropletContentScaleY.fastCoerceIn(0f, 1f), progress)
            ) {
                drawTabs()
            }
        }
        val mergedDropletBackdrop = rememberPrismalMergedSource(backdrop, shrunkTabsBackdrop)
        val dropletBackdrop = if (PrismalGlass.pipeline == PrismalGlassPipeline.Legacy) shrunkTabsBackdrop else mergedDropletBackdrop

        val interactivePrismalSpecular = remember(animationScope, tabWidth, isLtr, pressGlow) {
            PrismalPressRipple(
                animationScope = animationScope,
                intensity = pressGlow,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (visualIndex + 0.5f) * tabWidth + panelOffset
                        else size.width - (visualIndex + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        // ----------------------------------------------------
        // 1. BaseNavigationLayer: 普通可见导航栏
        // 渲染模式为 Base，当前 highlightedIndex 的 Tab 会自动隐藏（alpha=0）
        // ----------------------------------------------------
        CompositionLocalProvider(
            LocalPrismalTabRenderMode provides PrismalTabRenderMode.Base,
            LocalPrismalBottomTabVisualIndex provides { visualIndex },
            LocalPrismalBottomTabHighlightedIndex provides { highlightedIndex },
            LocalPrismalBottomTabScale provides {
                lerp(1f, 1.04f, pressProgress)
            }
        ) {
            Row(
                Modifier
                    .graphicsLayer {
                        translationX = panelOffset
                    }
                    .drawPrismalGlass(
                        backdrop = backdrop,
                        shape = { PrismalCapsule() },
                        specular = specular,
                        effects = {
                            applyPrismalGlassEffects(
                                density = density,
                                adaptiveLuminance = adaptiveLuminance,
                                luminance = luminance(),
                                blurRadiusPx = with(density) { blurRadius.toPx() },
                                refractionHeightPx = with(density) { refractionHeight.toPx() },
                                refractionAmountPx = with(density) { refractionAmount.toPx() }
                            )
                        },
                        layerBlock = {
                            val scale = lerp(1f, 1f + 16.dp.toPx() / size.width, pressProgress)
                            scaleX = scale
                            scaleY = scale
                        },
                        onDrawSurface = {
                            drawRect(containerColor)
                        }
                    )
                    .height(64.dp)
                    .fillMaxWidth()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

        // ----------------------------------------------------
        // 2. HiddenSamplingLayer: 隐藏采样层
        // 渲染模式为 GlassContent，保留完整 Tab 内容供 tabsBackdrop 录制
        // 注意：alpha(0f) 必须在外层修饰主绘制，而 prismalGlassLayer 记录内层图元
        // ----------------------------------------------------
        CompositionLocalProvider(
            LocalPrismalTabRenderMode provides PrismalTabRenderMode.GlassContent,
            LocalPrismalBottomTabVisualIndex provides { visualIndex },
            LocalPrismalBottomTabHighlightedIndex provides { highlightedIndex },
            LocalPrismalBottomTabScale provides {
                lerp(1f, DropletIconScale / dropletContentShrink, pressProgress)
            }
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .prismalGlassLayer(tabsBackdrop)
                    .graphicsLayer {
                        translationX = panelOffset
                    }
                    .drawPrismalGlass(
                        backdrop = backdrop,
                        shape = { PrismalCapsule() },
                        effects = {
                            applyPrismalGlassEffects(
                                density = density,
                                adaptiveLuminance = adaptiveLuminance,
                                luminance = luminance(),
                                blurRadiusPx = with(density) { blurRadius.toPx() },
                                refractionHeightPx = with(density) { refractionHeight.toPx() },
                                refractionAmountPx = with(density) { refractionAmount.toPx() }
                            )
                        },
                        specular = {
                            PrismalSpecular.Default.copy(alpha = 0.9f)
                        },
                        onDrawSurface = {
                            drawRect(containerColor)
                        }
                    )
                    .then(interactivePrismalSpecular.modifier)
                    .height(56.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .then(
                        if (tintDropletContent) {
                            Modifier.drawWithContent {
                                val paint = Paint().apply {
                                    colorFilter = ColorFilter.tint(effectiveDropletTint)
                                }
                                drawContext.canvas.saveLayer(
                                    Rect(0f, 0f, size.width, size.height),
                                    paint
                                )
                                drawContent()
                                drawContext.canvas.restore()
                            }
                        } else {
                            Modifier
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

        // ----------------------------------------------------
        // 3. DropletLayer: 移动的选中液滴
        // translationX 由浮点 visualIndex 驱动，内含蓝色折射图标与高级通透水滴质感
        // ----------------------------------------------------
        Box(
            Modifier
                .padding(horizontal = 4.dp)
                .graphicsLayer {
                    val x = if (isLtr) visualIndex * tabWidth + panelOffset else size.width - (visualIndex + 1f) * tabWidth + panelOffset
                    translationX = if (renderWithLowOverhead) x else x.fastRoundToInt().toFloat()
                }
                .then(interactivePrismalSpecular.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .height(56.dp)
                .fillMaxWidth(1f / tabsCount)
                .then(
                    if (renderWithLowOverhead) {
                        Modifier
                    } else {
                        Modifier.layout { measurable, constraints ->
                            val w = constraints.maxWidth
                            val h = constraints.maxHeight
                            val (sx, sy) = dropletScale(dampedDragAnimation)
                            val pw = (w * sx).fastRoundToInt()
                            val ph = (h * sy).fastRoundToInt()
                            val placeable = measurable.measure(Constraints.fixed(pw, ph))
                            layout(w, h) {
                                placeable.place((w - pw) / 2, (h - ph) / 2)
                            }
                        }
                    }
                )
                .drawPrismalGlass(
                    backdrop = dropletBackdrop,
                    shape = { PrismalCapsule() },
                    effects = {
                        val progress = pressProgress
                        val effectScale = if (renderWithLowOverhead) 1f else dampedDragAnimation.scaleY
                        // 与按压/拖拽膨胀进度严格联动：平时清爽平整，按压膨胀时自然产生凸透镜曲率与彩虹色散
                        prismalLens(
                            refractionHeight = with(density) { dropletRefractionHeight.toPx() } * effectScale * progress,
                            refractionAmount = with(density) { dropletRefractionAmount.toPx() } * effectScale * progress,
                            depthEffect = true,
                            chromaticAberration = (dropletChromaticAberration * progress).coerceAtLeast(0f)
                        )
                    },
                    specular = {
                        // 平时无高光，按压膨胀时水滴边缘高光弧自然亮起
                        val progress = pressProgress
                        PrismalSpecular.Default.copy(alpha = progress)
                    },
                    depthShadow = {
                        // 柔和浮动阴影，膨胀时随水滴隆起悬浮产生
                        val progress = pressProgress
                        PrismalDepthShadow(
                            radius = 6.dp * progress,
                            offset = DpOffset(0.dp, 2.dp * progress),
                            color = Color.Black.copy(alpha = 0.12f * progress)
                        )
                    },
                    depthInset = null,
                    layerBlock = if (renderWithLowOverhead) {
                        {
                            val (sx, sy) = dropletScale(dampedDragAnimation)
                            scaleX = sx
                            scaleY = sy
                        }
                    } else null,
                    onDrawSurface = {
                        val progress = pressProgress

                        // 1. 静止时：提供极浅半透明指示层（深色模式微白，浅色模式微蓝），确保选中的 Tab 清晰可见
                        drawRect(
                            if (isLightTheme) Color(0xFF0455E5).copy(alpha = 0.08f)
                            else Color.White.copy(0.08f),
                            alpha = 1f - progress
                        )

                        // 2. 膨胀时：100% 晶莹通透无白雾！彻底移除任何 BlendMode.Plus 白色加法，仅保留微量暗调增强液滴边缘立体厚度
                        if (progress > 0f) {
                            drawRect(Color.Black.copy(alpha = 0.02f * progress))
                        }
                    }
                )
        )
    }
}

// 精准设定为 1.30 倍膨胀系数（高度约 72.8dp），水滴张力饱满适中
private const val DropletPressedScale = 1.30f
private const val DropletIconScale = 1.05f

private fun dropletScale(motion: PrismalSpringMotion): Pair<Float, Float> {
    val velocity = motion.velocity / 10f
    val sx = motion.scaleX / (1f - (velocity * 0.75f).fastCoerceIn(-0.15f, 0.15f))
    val sy = motion.scaleY * (1f - (velocity * 0.25f).fastCoerceIn(-0.15f, 0.15f))
    return sx to sy
}
