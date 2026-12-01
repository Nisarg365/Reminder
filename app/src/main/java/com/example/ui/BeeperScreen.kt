package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.beeper.BeepTone
import com.example.service.BeeperForegroundService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private data class IntervalPreset(
    val seconds: Int,
    val label: String,
    val isDefaultFiveMin: Boolean = false,
)

private val INTERVAL_PRESETS = listOf(
    IntervalPreset(60, "1 min"),
    IntervalPreset(300, "5 min", isDefaultFiveMin = true),
    IntervalPreset(600, "10 min"),
    IntervalPreset(900, "15 min"),
    IntervalPreset(1800, "30 min"),
)

@Composable
fun BeeperScreen(
    uiState: BeeperUiState,
    onToggleBeeper: () -> Unit,
    onResetCycle: () -> Unit,
    onSelectInterval: (Int) -> Unit,
    onSelectTone: (BeepTone) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVibrateChange: (Boolean) -> Unit,
    onTestBeep: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onDismissNotificationHint: () -> Unit,
) {
    val isRunning = uiState.status.isRunning
    val primaryColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.background

    val ambientColor by animateColorAsState(
        targetValue = if (isRunning) {
            primaryColor.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.05f)
        },
        animationSpec = tween(durationMillis = 500),
        label = "ambientGlow",
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = bgColor,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(ambientColor, bgColor),
                        center = Offset(500f, 380f),
                        radius = 1100f,
                    ),
                )
                .padding(innerPadding),
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val isWide = maxWidth >= 720.dp
                val dialSize = when {
                    isWide -> 260.dp
                    maxWidth < 360.dp -> 216.dp
                    else -> 248.dp
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = if (isWide) 980.dp else 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    TopStudioHeader(
                        isRunning = isRunning,
                        isBeepingNow = uiState.status.isBeepingNow || uiState.isTestingBeep,
                        onTestBeep = onTestBeep,
                    )

                    AnimatedVisibility(
                        visible = uiState.showNotificationHint && isRunning,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        NotificationPermissionBanner(
                            onEnable = onRequestNotificationPermission,
                            onDismiss = onDismissNotificationHint,
                        )
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                DialAndControlPanel(
                                    uiState = uiState,
                                    dialSize = dialSize,
                                    onToggleBeeper = onToggleBeeper,
                                    onResetCycle = onResetCycle,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                StudioSettingsCard(
                                    uiState = uiState,
                                    onSelectInterval = onSelectInterval,
                                    onSelectTone = onSelectTone,
                                    onVolumeChange = onVolumeChange,
                                    onVibrateChange = onVibrateChange,
                                    onTestBeep = onTestBeep,
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            DialAndControlPanel(
                                uiState = uiState,
                                dialSize = dialSize,
                                onToggleBeeper = onToggleBeeper,
                                onResetCycle = onResetCycle,
                            )
                            StudioSettingsCard(
                                uiState = uiState,
                                onSelectInterval = onSelectInterval,
                                onSelectTone = onSelectTone,
                                onVolumeChange = onVolumeChange,
                                onVibrateChange = onVibrateChange,
                                onTestBeep = onTestBeep,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun TopStudioHeader(
    isRunning: Boolean,
    isBeepingNow: Boolean,
    onTestBeep: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                StatusBadge(
                    isRunning = isRunning,
                    isBeepingNow = isBeepingNow,
                )
            }
            Text(
                text = if (isRunning) {
                    "Chimes automatically in background"
                } else {
                    "Turn on to beep every 5 minutes"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onTestBeep)
                .testTag("header_test_beep_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = stringResource(R.string.action_test_beep),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Test",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(
    isRunning: Boolean,
    isBeepingNow: Boolean,
) {
    val dotColor by animateColorAsState(
        targetValue = when {
            isBeepingNow -> MaterialTheme.colorScheme.tertiary
            isRunning -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "statusDotColor",
    )
    val containerColor by animateColorAsState(
        targetValue = if (isRunning) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "statusBadgeBg",
    )

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        modifier = Modifier.testTag("status_badge"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = if (isRunning) {
                    stringResource(R.string.status_active)
                } else {
                    stringResource(R.string.status_standby)
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isRunning) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun NotificationPermissionBanner(
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.permission_notif_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onEnable,
                modifier = Modifier.testTag("enable_notifications_button"),
            ) {
                Text(stringResource(R.string.permission_notif_enable))
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss notification hint",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun DialAndControlPanel(
    uiState: BeeperUiState,
    dialSize: Dp,
    onToggleBeeper: () -> Unit,
    onResetCycle: () -> Unit,
) {
    val status = uiState.status
    val isRunning = status.isRunning
    val totalSec = status.intervalSeconds.coerceAtLeast(1)
    val remainingSec = status.remainingSeconds.coerceIn(0, totalSec)
    val rawProgress = if (isRunning) {
        1f - (remainingSec.toFloat() / totalSec.toFloat())
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "dialSweep",
    )

    val isPulsing = status.isBeepingNow || uiState.isTestingBeep
    val infiniteTransition = rememberInfiniteTransition(label = "ringPulse")
    val idlePulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathingRing",
    )
    val beepFlashScale by animateFloatAsState(
        targetValue = if (isPulsing) 1.07f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "beepScale",
    )

    val activeColor = if (isPulsing) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickInactiveColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = Modifier
            .size(dialSize + 24.dp)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("countdown_dial"),
        ) {
            val diameter = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = (diameter / 2f) - 18.dp.toPx()

            // Outer subtle halo when active
            if (isRunning || isPulsing) {
                val haloScale = if (isPulsing) beepFlashScale else idlePulse
                drawCircle(
                    color = activeColor.copy(alpha = if (isPulsing) 0.22f else 0.08f),
                    radius = radius * haloScale,
                    center = center,
                )
            }

            // 60 studio precision tick marks
            val tickCount = 60
            val outerR = radius + 10.dp.toPx()
            val innerMajorR = radius + 1.dp.toPx()
            val innerMinorR = radius + 4.dp.toPx()
            for (i in 0 until tickCount) {
                val angleDeg = -90.0 + (i * (360.0 / tickCount))
                val angleRad = Math.toRadians(angleDeg)
                val isMajor = i % 5 == 0
                val startR = if (isMajor) innerMajorR else innerMinorR
                val tickProgress = i.toFloat() / tickCount.toFloat()
                val lit = isRunning && tickProgress <= animatedProgress
                drawLine(
                    color = if (lit) activeColor.copy(alpha = 0.9f) else tickInactiveColor,
                    start = Offset(
                        x = center.x + (startR * cos(angleRad)).toFloat(),
                        y = center.y + (startR * sin(angleRad)).toFloat(),
                    ),
                    end = Offset(
                        x = center.x + (outerR * cos(angleRad)).toFloat(),
                        y = center.y + (outerR * sin(angleRad)).toFloat(),
                    ),
                    strokeWidth = if (isMajor) 2.5.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Track ring
            val arcDiameter = radius * 2f - 18.dp.toPx()
            val arcTopLeft = Offset(
                x = center.x - arcDiameter / 2f,
                y = center.y - arcDiameter / 2f,
            )
            val strokePx = 10.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Active progress arc
            if (isRunning) {
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = Size(arcDiameter, arcDiameter),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        // Inner numeric readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Text(
                text = BeeperForegroundService.formatMinSec(remainingSec),
                style = MaterialTheme.typography.displayLarge,
                color = if (isRunning) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("countdown_text"),
            )

            val subtitleText = when {
                isPulsing -> "BEEP!"
                isRunning && status.nextBeepEpochMillis != null -> {
                    "Next at ${formatClockTime(status.nextBeepEpochMillis)}"
                }
                else -> "Every ${BeeperForegroundService.formatIntervalShort(totalSec)} • Ready"
            }

            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isPulsing) FontWeight.Bold else FontWeight.Medium,
                color = if (isPulsing) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (isRunning) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = "${status.beepsPlayed} ${if (status.beepsPlayed == 1) "beep" else "beeps"} played",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }

    // Primary Power Toggle & Secondary Reset
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 400.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val buttonBg by animateColorAsState(
            targetValue = if (isRunning) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.primary
            },
            label = "powerBtnBg",
        )
        val buttonContent by animateColorAsState(
            targetValue = if (isRunning) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimary
            },
            label = "powerBtnFg",
        )

        Button(
            onClick = onToggleBeeper,
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonBg,
                contentColor = buttonContent,
            ),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .weight(1f)
                .height(62.dp)
                .testTag("power_toggle_button"),
        ) {
            Icon(
                imageVector = if (isRunning) {
                    Icons.Rounded.PowerSettingsNew
                } else {
                    Icons.Rounded.NotificationsActive
                },
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (isRunning) {
                    stringResource(R.string.action_turn_off)
                } else {
                    stringResource(R.string.action_turn_on)
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }

        AnimatedVisibility(visible = isRunning) {
            OutlinedButton(
                onClick = onResetCycle,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .height(62.dp)
                    .testTag("reset_cycle_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.action_reset_cycle),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioSettingsCard(
    uiState: BeeperUiState,
    onSelectInterval: (Int) -> Unit,
    onSelectTone: (BeepTone) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVibrateChange: (Boolean) -> Unit,
    onTestBeep: () -> Unit,
) {
    val settings = uiState.settings

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Interval Section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.label_interval),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    INTERVAL_PRESETS.forEach { preset ->
                        val selected = settings.intervalSeconds == preset.seconds
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectInterval(preset.seconds) },
                            label = {
                                Text(
                                    text = if (preset.isDefaultFiveMin) "${preset.label} ★" else preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier.testTag("interval_chip_${preset.seconds}"),
                        )
                    }
                }
            }

            // Tone Profile Section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.label_sound_profile),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    TextButton(
                        onClick = onTestBeep,
                        modifier = Modifier.testTag("card_test_beep_button"),
                    ) {
                        Text(stringResource(R.string.action_test_beep))
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BeepTone.entries.forEach { tone ->
                        val selected = settings.beepTone == tone
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTone(tone) },
                            label = {
                                Text(
                                    text = tone.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier.testTag("tone_chip_${tone.id}"),
                        )
                    }
                }
                Text(
                    text = settings.beepTone.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Volume Slider
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.label_volume),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${(settings.volume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Slider(
                    value = settings.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0.15f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("volume_slider"),
                )
            }

            // Vibration Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onVibrateChange(!settings.vibrateEnabled) }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Vibration,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.label_vibrate),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Switch(
                    checked = settings.vibrateEnabled,
                    onCheckedChange = onVibrateChange,
                    modifier = Modifier.testTag("vibrate_switch"),
                )
            }
        }
    }
}

private fun formatClockTime(epochMillis: Long): String {
    val formatter = SimpleDateFormat("h:mm:ss a", Locale.getDefault())
    return formatter.format(Date(epochMillis))
}
