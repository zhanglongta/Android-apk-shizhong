package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.ClockMonoFamily
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalClockPalette

@Composable
fun PinEntryDialog(
    title: String,
    subtitle: String,
    expectedPin: String?, // null = setup mode (accept any 4 digits)
    onDismiss: () -> Unit,
    onPinConfirmed: (String) -> Unit,
) {
    val palette = LocalClockPalette.current
    var input by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun onDigit(d: String) {
        if (input.length >= 4) return
        errorMsg = null
        input += d
        if (input.length == 4) {
            if (expectedPin == null || input == expectedPin) {
                onPinConfirmed(input)
            } else {
                errorMsg = "密码不正确，请重试"
                input = ""
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.outline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = errorMsg ?: subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMsg != null) DangerRed else palette.secondaryText,
                )
                Spacer(Modifier.height(18.dp))

                // 4 PIN dots
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < input.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (filled) palette.accent else palette.outline),
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("取消", "0", "⌫"),
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { label ->
                                Surface(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clickable {
                                            when (label) {
                                                "取消" -> onDismiss()
                                                "⌫" -> if (input.isNotEmpty()) {
                                                    input = input.dropLast(1)
                                                    errorMsg = null
                                                }
                                                else -> onDigit(label)
                                            }
                                        },
                                    shape = CircleShape,
                                    color = if (label == "取消" || label == "⌫") {
                                        palette.surface.copy(alpha = 0.2f)
                                    } else {
                                        palette.surfaceAlt
                                    },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            fontFamily = if (label.length == 1 && label[0].isDigit()) ClockMonoFamily else null,
                                            fontSize = if (label == "取消") 13.sp else 20.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (label == "取消") palette.secondaryText else palette.primaryText,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
