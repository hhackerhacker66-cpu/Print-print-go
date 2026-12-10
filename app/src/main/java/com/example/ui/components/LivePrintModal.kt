package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.printing.LivePrintPhase
import com.example.engine.printing.LivePrintState
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun LivePrintModal(
    state: LivePrintState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onFallbackSystemPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    val animatedProgress by animateFloatAsState(
        targetValue = (state.progressPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 280),
        label = "print_progress"
    )

    val canDismiss = state.phase in setOf(
        LivePrintPhase.COMPLETED,
        LivePrintPhase.ERROR,
        LivePrintPhase.CANCELLED
    )

    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("live_print_dialog"),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val (pillBg, pillText, pillLabel) = when (state.phase) {
                    LivePrintPhase.COMPLETED -> Triple(StatusSuccess.copy(alpha = 0.14f), StatusSuccess, "PRINT COMPLETED")
                    LivePrintPhase.ERROR -> Triple(StatusError.copy(alpha = 0.14f), StatusError, "PRINTER ERROR")
                    LivePrintPhase.CANCELLED -> Triple(StatusWarning.copy(alpha = 0.14f), StatusWarning, "JOB CANCELLED")
                    LivePrintPhase.PAUSED -> Triple(StatusWarning.copy(alpha = 0.14f), StatusWarning, "PAUSED")
                    else -> Triple(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.primary,
                        "LIVE PRINTING"
                    )
                }

                Surface(shape = CircleShape, color = pillBg) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = pillText,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))

                AnimatedPrinterSymbol(
                    phase = state.phase,
                    primaryColor = MaterialTheme.colorScheme.primary,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    surfaceVariant = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(114.dp)
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "${state.progressPercent}%",
                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = MonoFontFamily),
                    color = when (state.phase) {
                        LivePrintPhase.COMPLETED -> StatusSuccess
                        LivePrintPhase.ERROR -> StatusError
                        else -> MaterialTheme.colorScheme.primary
                    }
                )

                Text(
                    text = "Page ${state.currentPage.coerceAtLeast(1)} of ${state.totalPages.coerceAtLeast(1)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(CircleShape),
                    color = when (state.phase) {
                        LivePrintPhase.COMPLETED -> StatusSuccess
                        LivePrintPhase.ERROR -> StatusError
                        LivePrintPhase.PAUSED -> StatusWarning
                        else -> MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )

                Spacer(Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = state.jobName.ifBlank { "Print Document" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${state.printerName} • ${state.printerEndpoint}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = state.errorMessage ?: state.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.errorMessage != null) StatusError else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                when (state.phase) {
                    LivePrintPhase.PREPARING,
                    LivePrintPhase.CONNECTING,
                    LivePrintPhase.PRINTING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onPause,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("live_print_pause_btn")
                            ) {
                                Icon(Icons.Filled.Pause, contentDescription = "Pause printing", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pause")
                            }
                            OutlinedButton(
                                onClick = onCancel,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("live_print_cancel_btn"),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError)
                            ) {
                                Icon(Icons.Filled.Cancel, contentDescription = "Cancel printing", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel")
                            }
                        }
                    }

                    LivePrintPhase.PAUSED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onResume,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("live_print_resume_btn")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Resume printing", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Resume")
                            }
                            OutlinedButton(
                                onClick = onCancel,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError)
                            ) {
                                Text("Cancel")
                            }
                        }
                    }

                    LivePrintPhase.ERROR,
                    LivePrintPhase.CANCELLED -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.canFallbackToSystemPrint) {
                                Button(
                                    onClick = onFallbackSystemPrint,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("live_print_fallback_os_btn")
                                ) {
                                    Text("Print via Android Print Spooler")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onRetry,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("live_print_retry_btn")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Retry printing", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry")
                                }
                                OutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("live_print_close_btn")
                                ) {
                                    Text("Close")
                                }
                            }
                        }
                    }

                    LivePrintPhase.COMPLETED -> {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_print_done_btn")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = "Printing complete", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Done")
                        }
                    }

                    LivePrintPhase.IDLE -> Unit
                }
            }
        }
    }
}

@Composable
private fun AnimatedPrinterSymbol(
    phase: LivePrintPhase,
    primaryColor: Color,
    accentColor: Color,
    surfaceVariant: Color,
    modifier: Modifier = Modifier
) {
    val isActive = phase == LivePrintPhase.PREPARING ||
        phase == LivePrintPhase.CONNECTING ||
        phase == LivePrintPhase.PRINTING

    val transition = rememberInfiniteTransition(label = "printer_anim")
    val paperSlide by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "paper_slide"
    )
    val ledAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "led_blink"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (phase == LivePrintPhase.COMPLETED) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(StatusSuccess.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Print completed",
                    tint = StatusSuccess,
                    modifier = Modifier.size(56.dp)
                )
            }
        } else if (phase == LivePrintPhase.ERROR) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(StatusError.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "Printer error",
                    tint = StatusError,
                    modifier = Modifier.size(56.dp)
                )
            }
        } else {
            Canvas(modifier = Modifier.size(110.dp)) {
                val w = size.width
                val h = size.height

                // Outer halo ring
                drawCircle(
                    color = primaryColor.copy(alpha = 0.10f),
                    radius = w * 0.48f
                )

                // Top paper input tray
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.28f, h * 0.14f),
                    size = Size(w * 0.44f, h * 0.20f),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = primaryColor,
                    topLeft = Offset(w * 0.28f, h * 0.14f),
                    size = Size(w * 0.44f, h * 0.20f),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(width = 3.5f)
                )

                // Main printer chassis
                drawRoundRect(
                    color = primaryColor,
                    topLeft = Offset(w * 0.14f, h * 0.30f),
                    size = Size(w * 0.72f, h * 0.34f),
                    cornerRadius = CornerRadius(14f, 14f)
                )

                // Glowing status LED
                drawCircle(
                    color = if (isActive) accentColor.copy(alpha = ledAlpha) else StatusWarning,
                    radius = w * 0.036f,
                    center = Offset(w * 0.26f, h * 0.42f)
                )

                // Output slot
                drawRoundRect(
                    color = Color(0xFF0F172A),
                    topLeft = Offset(w * 0.24f, h * 0.54f),
                    size = Size(w * 0.52f, h * 0.06f),
                    cornerRadius = CornerRadius(4f, 4f)
                )

                // Animated paper emerging from output slot
                val slideOffset = if (isActive) paperSlide * (h * 0.14f) else h * 0.08f
                val sheetTop = h * 0.57f
                val sheetHeight = (h * 0.17f) + slideOffset
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.29f, sheetTop),
                    size = Size(w * 0.42f, sheetHeight.coerceAtMost(h * 0.34f)),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(w * 0.29f, sheetTop),
                    size = Size(w * 0.42f, sheetHeight.coerceAtMost(h * 0.34f)),
                    cornerRadius = CornerRadius(5f, 5f),
                    style = Stroke(width = 3f)
                )

                // Simulated printed text lines on emerging sheet
                val lineY1 = sheetTop + (h * 0.08f)
                val lineY2 = sheetTop + (h * 0.15f)
                if (lineY1 < sheetTop + sheetHeight - 8f) {
                    drawLine(
                        color = surfaceVariant,
                        start = Offset(w * 0.35f, lineY1),
                        end = Offset(w * 0.65f, lineY1),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                }
                if (lineY2 < sheetTop + sheetHeight - 8f) {
                    drawLine(
                        color = primaryColor.copy(alpha = 0.45f),
                        start = Offset(w * 0.35f, lineY2),
                        end = Offset(w * 0.58f, lineY2),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}
