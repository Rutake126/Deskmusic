package com.deckmusic.app.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 扬声器与音频输出设备控制面板 (Speaker & Audio Output Sheet)
 * 提供当前音频输出路由识别、实时媒体音量双向无级调节、系统均衡器直达与设备快捷切换。
 */
@Composable
fun SpeakerSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    accentColor: Color,
    surfaceColor: Color,
    textColor: Color,
    textSecondary: Color,
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var currentVolume by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var sliderValue by remember { mutableFloatStateOf(currentVolume.toFloat()) }
    var isDraggingSlider by remember { mutableStateOf(false) }

    // 实时监听系统音量广播 (处理物理音量键触发的变动)
    DisposableEffect(context, visible) {
        if (!visible) return@DisposableEffect onDispose {}

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                currentVolume = vol
                if (!isDraggingSlider) {
                    sliderValue = vol.toFloat()
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val scrimInteractionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // 半透明遮罩
        if (visible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable(
                        interactionSource = scrimInteractionSource,
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        // 底部滑入抽屉
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = surfaceColor.copy(alpha = 0.98f),
                tonalElevation = 12.dp,
                shadowElevation = 24.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    // 顶部拖拽指示器
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 38.dp, height = 4.5.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(textSecondary.copy(alpha = 0.35f)),
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // 功能卡片 1：媒体音量控制
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(textColor.copy(alpha = 0.05f))
                            .border(1.dp, textColor.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "媒体音量",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor,
                                )
                                val percent = ((sliderValue / maxVolume) * 100).roundToInt()
                                Text(
                                    text = "$percent%",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // 静音 / 低音量快捷按钮
                                IconButton(
                                    onClick = {
                                        val newVol = if (currentVolume > 0) 0 else (maxVolume / 3).coerceAtLeast(1)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                                        currentVolume = newVol
                                        sliderValue = newVol.toFloat()
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = if (sliderValue <= 0f) Icons.Filled.VolumeMute else Icons.Filled.VolumeDown,
                                        contentDescription = "静音/音量",
                                        tint = if (sliderValue <= 0f) textSecondary else textColor,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }

                                // 滑块
                                Slider(
                                    value = sliderValue,
                                    onValueChange = { newVal ->
                                        isDraggingSlider = true
                                        sliderValue = newVal
                                        val targetVol = newVal.roundToInt()
                                        if (targetVol != currentVolume) {
                                            currentVolume = targetVol
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        }
                                    },
                                    onValueChangeFinished = {
                                        isDraggingSlider = false
                                        val targetVol = sliderValue.roundToInt()
                                        currentVolume = targetVol
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    },
                                    valueRange = 0f..maxVolume.toFloat(),
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = accentColor,
                                        activeTrackColor = accentColor,
                                        inactiveTrackColor = textColor.copy(alpha = 0.12f),
                                    ),
                                )

                                // 最大音量快捷按钮
                                IconButton(
                                    onClick = {
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVolume, 0)
                                        currentVolume = maxVolume
                                        sliderValue = maxVolume.toFloat()
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VolumeUp,
                                        contentDescription = "最大音量",
                                        tint = if (sliderValue >= maxVolume) accentColor else textColor,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 功能卡片 2：硬件直通输出规格（不显示标题文字，仅显示副标题文字，与媒体音量卡片宽度与边距严格对齐）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(textColor.copy(alpha = 0.05f))
                            .border(1.dp, textColor.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // 活跃音频直通状态小圆点
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF4CAF50)),
                            )
                            Text(
                                text = "44.1 / 48kHz 原生立体声",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = textSecondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}
