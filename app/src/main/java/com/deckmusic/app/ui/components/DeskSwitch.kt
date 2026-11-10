@file:Suppress("DEPRECATION_ERROR")

package com.deckmusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * [DeskSwitch] 默认颜色规范。
 * - 开启状态（checked）：使用底部导航栏同款经典科技蓝（#0455E5），滑块保持纯白。
 * - 默认未开启状态（unchecked）：使用中性浅灰/深灰（#E2E8F0 / #334155），滑块保持纯白。
 */
object DeskSwitchDefaults {
    /** 与底部导航栏同款经典科技蓝 */
    val BlueAccent = Color(0xFF0455E5)

    /** 默认（未开启）浅色模式下的浅灰轨道底色 (Slate 200) */
    val LightGrayTrack = Color(0xFFE2E8F0)

    /** 默认（未开启）深色模式下的深灰轨道底色 (Slate 700) */
    val DarkGrayTrack = Color(0xFF334155)

    @Composable
    fun colors(
        checkedThumbColor: Color = Color.White,
        checkedTrackColor: Color = BlueAccent,
        checkedBorderColor: Color = Color.Transparent,
        uncheckedThumbColor: Color = Color.White,
        uncheckedTrackColor: Color = if (MaterialTheme.colorScheme.background.luminance() <= 0.5f) DarkGrayTrack else LightGrayTrack,
        uncheckedBorderColor: Color = Color.Transparent,
        disabledCheckedThumbColor: Color = checkedThumbColor.copy(alpha = 0.70f),
        disabledCheckedTrackColor: Color = checkedTrackColor.copy(alpha = 0.38f),
        disabledCheckedBorderColor: Color = Color.Transparent,
        disabledUncheckedThumbColor: Color = uncheckedThumbColor.copy(alpha = 0.70f),
        disabledUncheckedTrackColor: Color = uncheckedTrackColor.copy(alpha = 0.38f),
        disabledUncheckedBorderColor: Color = Color.Transparent,
    ): SwitchColors = SwitchDefaults.colors(
        checkedThumbColor = checkedThumbColor,
        checkedTrackColor = checkedTrackColor,
        checkedBorderColor = checkedBorderColor,
        uncheckedThumbColor = uncheckedThumbColor,
        uncheckedTrackColor = uncheckedTrackColor,
        uncheckedBorderColor = uncheckedBorderColor,
        disabledCheckedThumbColor = disabledCheckedThumbColor,
        disabledCheckedTrackColor = disabledCheckedTrackColor,
        disabledCheckedBorderColor = disabledCheckedBorderColor,
        disabledUncheckedThumbColor = disabledUncheckedThumbColor,
        disabledUncheckedTrackColor = disabledUncheckedTrackColor,
        disabledUncheckedBorderColor = disabledUncheckedBorderColor,
    )
}

/**
 * 保持滑块尺寸统一的开关组件。
 *
 * 原生 Material 3 Switch 在未开启状态下圆形滑块直径为 16.dp，开启状态下会变大为 24.dp。
 * 本组件以未开启状态下的圆形尺寸（16.dp）为标准，使开启与未开启状态下的圆形滑块大小完全保持统一。
 */
@Composable
fun DeskSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SwitchColors = DeskSwitchDefaults.colors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val targetTrackColor = if (enabled) {
        if (checked) colors.checkedTrackColor else colors.uncheckedTrackColor
    } else {
        if (checked) colors.disabledCheckedTrackColor else colors.disabledUncheckedTrackColor
    }

    val targetThumbColor = if (enabled) {
        if (checked) colors.checkedThumbColor else colors.uncheckedThumbColor
    } else {
        if (checked) colors.disabledCheckedThumbColor else colors.disabledUncheckedThumbColor
    }

    val targetBorderColor = if (enabled) {
        if (checked) colors.checkedBorderColor else colors.uncheckedBorderColor
    } else {
        if (checked) colors.disabledCheckedBorderColor else colors.disabledUncheckedBorderColor
    }

    val animatedTrackColor by animateColorAsState(
        targetValue = targetTrackColor,
        animationSpec = tween(durationMillis = 200),
        label = "DeskSwitchTrackColor",
    )

    val animatedThumbColor by animateColorAsState(
        targetValue = targetThumbColor,
        animationSpec = tween(durationMillis = 200),
        label = "DeskSwitchThumbColor",
    )

    val animatedBorderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = 200),
        label = "DeskSwitchBorderColor",
    )

    // 未开启状态下的滑块标准尺寸：直径 16.dp
    // 轨道尺寸：宽 52.dp，高 32.dp
    // 开启/关闭时，滑块均保持 16.dp 直径
    // 未开启时左边距为 8.dp，开启时左边距为 52.dp - 16.dp - 8.dp = 28.dp
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 28.dp else 8.dp,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "DeskSwitchThumbOffset",
    )

    val toggleableModifier = if (onCheckedChange != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(toggleableModifier)
            .wrapContentSize(Alignment.Center)
            .requiredSize(52.dp, 32.dp)
            .border(2.dp, animatedBorderColor, CircleShape)
            .background(animatedTrackColor, CircleShape),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(thumbOffset.roundToPx(), 0)
                    }
                }
                .indication(
                    interactionSource = interactionSource,
                    indication = rememberRipple(
                        bounded = false,
                        radius = 20.dp,
                    ),
                )
                .requiredSize(16.dp)
                .background(animatedThumbColor, CircleShape),
        )
    }
}
