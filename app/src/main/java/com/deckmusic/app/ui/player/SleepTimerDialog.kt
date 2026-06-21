package com.deckmusic.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deckmusic.app.R

@Composable
fun SleepTimerDialog(
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedMinutes by rememberSaveable { mutableIntStateOf(30) }
    var isEditing by rememberSaveable { mutableStateOf(false) }
    var editedMinutes by rememberSaveable { mutableStateOf("30") }
    val panelColor = Color(0xFFEFF5ED)
    val textColor = Color(0xFF171D18)
    val secondaryText = textColor.copy(alpha = 0.46f)
    val accent = Color(0xFF4E6354)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = panelColor.copy(alpha = 0.96f),
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(textColor.copy(alpha = 0.18f)),
                )
                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = "睡眠计时",
                    style = MaterialTheme.typography.titleSmall,
                    color = textColor.copy(alpha = 0.72f),
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(42.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimerStepButton(
                        label = "-",
                        color = secondaryText,
                        enabled = selectedMinutes > 0,
                        onClick = { selectedMinutes = (selectedMinutes - 1).coerceAtLeast(0) },
                    )
                    Spacer(modifier = Modifier.width(36.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isEditing) {
                            OutlinedTextField(
                                value = editedMinutes,
                                onValueChange = { input ->
                                    editedMinutes = input.filter(Char::isDigit).take(3)
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.headlineLarge.copy(
                                    color = textColor,
                                    textAlign = TextAlign.Center,
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Light,
                                ),
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                ),
                                modifier = Modifier.width(116.dp),
                            )
                        } else {
                            Text(
                                text = selectedMinutes.toString(),
                                fontSize = 54.sp,
                                lineHeight = 58.sp,
                                color = textColor,
                                fontWeight = FontWeight.Light,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.clickable {
                                    editedMinutes = selectedMinutes.toString()
                                    isEditing = true
                                },
                            )
                        }
                        Text(
                            text = "分钟",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.width(36.dp))
                    TimerStepButton(
                        label = "+",
                        color = secondaryText,
                        enabled = selectedMinutes < 999,
                        onClick = { selectedMinutes = (selectedMinutes + 1).coerceAtMost(999) },
                    )
                }
                if (isEditing) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { isEditing = false }) {
                            Text(text = "取消", color = secondaryText)
                        }
                        TextButton(
                            onClick = {
                                selectedMinutes = editedMinutes.toIntOrNull()?.coerceIn(0, 999) ?: selectedMinutes
                                editedMinutes = selectedMinutes.toString()
                                isEditing = false
                            },
                        ) {
                            Text(text = "确定", color = accent)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(34.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(15, 30, 60).forEach { minutes ->
                        Text(
                            text = "${minutes}分",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedMinutes == minutes) accent else secondaryText,
                            fontWeight = if (selectedMinutes == minutes) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.clickable {
                                selectedMinutes = minutes
                                editedMinutes = minutes.toString()
                                isEditing = false
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(42.dp))
                Button(
                    onClick = {
                        val minutes = if (isEditing) {
                            editedMinutes.toIntOrNull()?.coerceIn(0, 999) ?: selectedMinutes
                        } else {
                            selectedMinutes
                        }
                        selectedMinutes = minutes
                        editedMinutes = minutes.toString()
                        onSelectMinutes(minutes)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(
                        text = "设置计时",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerStepButton(
    label: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 26.sp,
            color = color.copy(alpha = if (enabled) 1f else 0.24f),
            fontWeight = FontWeight.Bold,
        )
    }
}
