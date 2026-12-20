package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.UnlockMethod
import com.example.ui.theme.LocalClockPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen tamper-resistant lock shield.
 * Blocks back navigation and accidental taps. Requires either a 2-second hold
 * or a 4-digit PIN to exit lock mode.
 */
@Composable
fun LockOverlay(
    unlockMethod: UnlockMethod,
    expectedPin: String,
    screenPinnedActive: Boolean,
    onUnlock: () -> Unit,
    onRequestScreenPin: (Boolean) -> Unit,
    onBlockedBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalClockPalette.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var showHint by remember { mutableStateOf(true) }
    var hintTrigger by remember { mutableStateOf(0) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var showPinUnlock by remember { mutableStateOf(false) }

    // Block back button when locked
    BackHandler(enabled = true) {
        showHint = true
        hintTrigger++
        onBlockedBack()
    }

    // Auto-hide hint after 4 seconds to keep bedside display completely clean
    LaunchedEffect(hintTrigger, isHolding, showPinUnlock) {
        if (!isHolding && !showPinUnlock && showHint) {
            delay(4000)
            showHint = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("lock_overlay_shield")
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                showHint = true
                hintTrigger++
            },
    ) {
        // Subtle tiny corner badge always showing locked status
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 20.dp),
            shape = RoundedCornerShape(999.dp),
            color = palette.surface.copy(alpha = if (showHint) 0.9f else 0.35f),
            border = BorderStroke(1.dp, palette.outline.copy(alpha = if (showHint) 1f else 0.4f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = "已锁定",
                    tint = palette.accent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "已锁定",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                )
            }
        }

        // Interactive unlock dock shown on tap
        AnimatedVisibility(
            visible = showHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (unlockMethod == UnlockMethod.PIN && expectedPin.length == 4) {
                    Surface(
                        modifier = Modifier
                            .testTag("pin_unlock_trigger")
                            .clickable { showPinUnlock = true },
                        shape = RoundedCornerShape(999.dp),
                        color = palette.surface.copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_lock_open),
                                contentDescription = "输入密码解锁",
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "点击输入密码解锁",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryText,
                            )
                        }
                    }
                } else {
                    // Long-press 2-second hold button with circular progress arc
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(84.dp)
                            .testTag("hold_to_unlock_button")
                            .clip(CircleShape)
                            .background(palette.surface.copy(alpha = 0.92f))
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    isHolding = true
                                    holdProgress = 0f
                                    hintTrigger++
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                    val job = scope.launch {
                                        val durationMs = 2000L
                                        val stepMs = 25L
                                        var elapsed = 0L
                                        while (elapsed < durationMs) {
                                            delay(stepMs)
                                            elapsed += stepMs
                                            holdProgress = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onUnlock()
                                    }

                                    waitForUpOrCancellation()
                                    job.cancel()
                                    isHolding = false
                                    holdProgress = 0f
                                }
                            },
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                            drawArc(
                                color = palette.outline,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                            )
                            if (holdProgress > 0f) {
                                drawArc(
                                    color = palette.accent,
                                    startAngle = -90f,
                                    sweepAngle = 360f * holdProgress,
                                    useCenter = false,
                                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                        }
                        Icon(
                            painter = painterResource(
                                if (isHolding) R.drawable.ic_lock_open else R.drawable.ic_lock
                            ),
                            contentDescription = "长按 2 秒解锁",
                            tint = if (isHolding) palette.accent else palette.primaryText,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Text(
                        text = if (isHolding) "继续按住解锁…" else "长按圆圈 2 秒解锁",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText,
                    )
                }

                // Optional native Android Screen Pinning button to also lock Home/Recents keys
                Surface(
                    modifier = Modifier
                        .testTag("screen_pinning_button")
                        .clickable { onRequestScreenPin(!screenPinnedActive) },
                    shape = RoundedCornerShape(999.dp),
                    color = palette.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, palette.outline),
                ) {
                    Text(
                        text = if (screenPinnedActive) "取消系统屏幕固定" else "开启系统屏幕固定（屏蔽Home/多任务键）",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    if (showPinUnlock) {
        PinEntryDialog(
            title = "输入解锁密码",
            subtitle = "请输入设置的 4 位数字密码",
            expectedPin = expectedPin,
            onDismiss = { showPinUnlock = false },
            onPinConfirmed = {
                showPinUnlock = false
                onUnlock()
            },
        )
    }
}
