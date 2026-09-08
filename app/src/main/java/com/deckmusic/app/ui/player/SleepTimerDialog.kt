package com.deckmusic.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 睡眠定时底部面板 (Sleep Timer Sheet)
 * 紧凑沉浸式设计：支持大数字直接点击自定义输入、常用快捷预设、左右对称的取消/确认按钮。
 */
@Composable
fun SleepTimerDialog(
    visible: Boolean,
    isActive: Boolean = false,
    onSelectMinutes: (Int) -> Unit,
    onCancelTimer: () -> Unit = {},
    onDismiss: () -> Unit,
    accentColor: Color = Color(0xFF4E6354),
    surfaceColor: Color = Color(0xFF202621),
    textColor: Color = Color.White,
    textSecondary: Color = Color.White.copy(alpha = 0.65f),
) {
    var selectedMinutes by rememberSaveable { mutableIntStateOf(30) }
    var isEditing by rememberSaveable { mutableStateOf(false) }
    var customMinutesText by rememberSaveable { mutableStateOf("30") }
    val scrimInteractionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // 半透明遮罩蒙层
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
                    // 顶部拖拽指示把手
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 38.dp, height = 4.5.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(textSecondary.copy(alpha = 0.35f)),
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // 核心卡片：时长步进、自定义数字输入与快捷预设
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(textColor.copy(alpha = 0.05f))
                            .border(1.dp, textColor.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // 时间加减与自定义数字编辑区
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 减号步进按钮
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(textColor.copy(alpha = 0.07f))
                                        .clickable(enabled = selectedMinutes > 1) {
                                            val next = (selectedMinutes - 5).coerceAtLeast(1)
                                            selectedMinutes = next
                                            customMinutesText = next.toString()
                                            isEditing = false
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "−",
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedMinutes > 1) textColor else textColor.copy(alpha = 0.25f),
                                    )
                                }

                                // 居中大数字（支持直接点击自定义输入）
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable {
                                        customMinutesText = selectedMinutes.toString()
                                        isEditing = true
                                    },
                                ) {
                                    if (isEditing) {
                                        BasicTextField(
                                            value = customMinutesText,
                                            onValueChange = { input ->
                                                val digits = input.filter(Char::isDigit).take(3)
                                                customMinutesText = digits
                                                digits.toIntOrNull()?.let {
                                                    selectedMinutes = it.coerceIn(1, 999)
                                                }
                                            },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                fontSize = 52.sp,
                                                lineHeight = 56.sp,
                                                fontWeight = FontWeight.Light,
                                                color = textColor,
                                                textAlign = TextAlign.Center,
                                            ),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                                imeAction = ImeAction.Done,
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    val parsed = customMinutesText.toIntOrNull()?.coerceIn(1, 999) ?: selectedMinutes
                                                    selectedMinutes = parsed
                                                    customMinutesText = parsed.toString()
                                                    isEditing = false
                                                },
                                            ),
                                            cursorBrush = SolidColor(accentColor),
                                            modifier = Modifier.width(120.dp),
                                        )
                                    } else {
                                        Text(
                                            text = selectedMinutes.toString(),
                                            fontSize = 52.sp,
                                            lineHeight = 56.sp,
                                            fontWeight = FontWeight.Light,
                                            color = textColor,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isEditing) "输入自定义分钟 (1-999)" else "分钟后停止播放 · 点击自定义",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isEditing) accentColor else textSecondary,
                                    )
                                }

                                // 加号步进按钮
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(textColor.copy(alpha = 0.07f))
                                        .clickable(enabled = selectedMinutes < 999) {
                                            val next = (selectedMinutes + 5).coerceAtMost(999)
                                            selectedMinutes = next
                                            customMinutesText = next.toString()
                                            isEditing = false
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "+",
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedMinutes < 999) textColor else textColor.copy(alpha = 0.25f),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(22.dp))

                            // 快捷预设时长选项 (15, 30, 45, 60, 90)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(15, 30, 45, 60, 90).forEach { mins ->
                                    val isSelected = selectedMinutes == mins
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isSelected) accentColor.copy(alpha = 0.18f) else textColor.copy(alpha = 0.05f),
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) accentColor.copy(alpha = 0.45f) else Color.Transparent,
                                                RoundedCornerShape(12.dp),
                                            )
                                            .clickable {
                                                selectedMinutes = mins
                                                customMinutesText = mins.toString()
                                                isEditing = false
                                            }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${mins}分",
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) accentColor else textColor.copy(alpha = 0.78f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 时间卡片下方：左边取消按钮，右边确认按钮，左右对齐上面的卡片
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 左边：取消按钮
                        Button(
                            onClick = {
                                if (isActive) {
                                    onCancelTimer()
                                }
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(25.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = textColor.copy(alpha = 0.08f),
                                contentColor = textColor,
                            ),
                            border = BorderStroke(1.dp, textColor.copy(alpha = 0.12f)),
                        ) {
                            Text(
                                text = if (isActive) "关闭计时" else "取消",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        // 右边：确认按钮
                        Button(
                            onClick = {
                                val minutes = if (isEditing) {
                                    customMinutesText.toIntOrNull()?.coerceIn(1, 999) ?: selectedMinutes
                                } else {
                                    selectedMinutes
                                }
                                onSelectMinutes(minutes)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(25.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = textColor.copy(alpha = 0.08f),
                                contentColor = textColor,
                            ),
                            border = BorderStroke(1.dp, textColor.copy(alpha = 0.12f)),
                        ) {
                            Text(
                                text = "确认",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}
