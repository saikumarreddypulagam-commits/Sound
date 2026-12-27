package com.acousticlab.app.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acousticlab.app.audio.AudioAnalyzerEngine
import com.acousticlab.app.ui.theme.AmberAccent
import com.acousticlab.app.ui.theme.CyanAccent
import com.acousticlab.app.ui.theme.EmeraldPass
import com.acousticlab.app.ui.theme.RoseAlert
import com.acousticlab.app.ui.theme.SlateBorder
import com.acousticlab.app.ui.theme.SlateCard
import com.acousticlab.app.ui.theme.SlateSurface
import com.acousticlab.app.ui.theme.TextPrimary
import com.acousticlab.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun NoiseFinderScreen(
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit
) {
    val context = LocalContext.current
    val engine = remember { AudioAnalyzerEngine() }
    val state by engine.state.collectAsState()

    var calibrationOffset by remember { mutableFloatStateOf(0f) }
    var radarEnabled by remember { mutableStateOf(false) }
    var radarBaselineDb by remember { mutableFloatStateOf(42f) }
    var hapticsEnabled by remember { mutableStateOf(true) }

    val vibrator = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    LaunchedEffect(calibrationOffset) {
        engine.calibrationOffsetDb = calibrationOffset
    }

    // Subtle haptic feedback when Hot & Cold radar detects proximity increase
    LaunchedEffect(state.isRunning, radarEnabled, hapticsEnabled) {
        while (state.isRunning && radarEnabled && hapticsEnabled) {
            val delta = state.currentDb - radarBaselineDb
            if (delta > 3f) {
                val intervalMs = (900f - (delta * 35f)).toLong().coerceIn(180L, 850L)
                val strength = ((delta / 20f) * 200f).toInt().coerceIn(45, 220)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(28L, strength))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(28L)
                }
                delay(intervalMs)
            } else {
                delay(250L)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            engine.stop()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Noise Source Finder",
            style = MaterialTheme.typography.headlineMedium
        )

        if (!hasMicPermission) {
            PermissionRequiredCard(onRequestMicPermission = onRequestMicPermission)
            return@Column
        }

        // Control Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    if (state.isRunning) engine.stop() else engine.start()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isRunning) RoseAlert else CyanAccent,
                    contentColor = if (state.isRunning) Color.White else Color(0xFF041E24)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = if (state.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = if (state.isRunning) "Stop Scan" else "Start Diagnostics",
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = { engine.resetPeaks() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset Peaks",
                    tint = TextPrimary
                )
            }
        }

        // Real-time Decibel & Peak Hold Meter
        val animatedDb by animateFloatAsState(
            targetValue = state.currentDb,
            animationSpec = tween(durationMillis = 80),
            label = "dbMeter"
        )
        val dbColor = when {
            animatedDb >= 80f -> RoseAlert
            animatedDb >= 60f -> AmberAccent
            else -> CyanAccent
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SlateBorder, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (state.isRunning) String.format("%.1f", animatedDb) else "--.-",
                            color = dbColor,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "dB",
                            color = TextSecondary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "PEAK FREQ",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = if (state.isRunning) String.format("%.0f Hz", state.peakFrequencyHz) else "-- Hz",
                            color = AmberAccent,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Linear dB Bar
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    drawRoundRect(
                        color = SlateSurface,
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                    val fraction = ((animatedDb - 20f) / 85f).coerceIn(0f, 1f)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(EmeraldPass, CyanAccent, AmberAccent, RoseAlert)),
                        size = Size(size.width * fraction, size.height),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PeakStatChip(label = "MIN", value = state.minDb, active = state.isRunning)
                    PeakStatChip(label = "AVG", value = state.avgDb, active = state.isRunning)
                    PeakStatChip(label = "MAX", value = state.maxDb, active = state.isRunning, highlight = AmberAccent)
                }
            }
        }

        // Live FFT Frequency Spectrum Analyzer
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SlateBorder, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Live FFT Spectrum",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "30 Hz – 16 kHz",
                        color = CyanAccent,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .background(SlateSurface, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    val bars = state.spectrumBins
                    val count = bars.size
                    val gap = 3.dp.toPx()
                    val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)

                    // Reference grid lines
                    for (line in 1..3) {
                        val y = size.height * (line / 4f)
                        drawLine(
                            color = SlateBorder.copy(alpha = 0.6f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                    }

                    bars.forEachIndexed { idx, value ->
                        val h = (value.coerceIn(0.03f, 1f)) * size.height
                        val x = idx * (barW + gap)
                        val color = when {
                            idx < 8 -> AmberAccent
                            idx < 28 -> CyanAccent
                            else -> EmeraldPass
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, size.height - h),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("30Hz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("150Hz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("1kHz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("4kHz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("16kHz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        // Noise Source Classifier Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SlateCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, AmberAccent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AmberAccent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = state.classification.bandLabel.uppercase(),
                        color = AmberAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = state.classification.title,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = state.classification.suggestion,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }

        // Directional Hot & Cold Radar Mode
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SlateBorder, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, tint = CyanAccent)
                        Text("Hot & Cold Radar", style = MaterialTheme.typography.titleMedium)
                    }
                    Switch(
                        checked = radarEnabled,
                        onCheckedChange = {
                            radarEnabled = it
                            if (it && state.currentDb > 0f) {
                                radarBaselineDb = state.currentDb
                            }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = CyanAccent)
                    )
                }

                if (radarEnabled) {
                    val delta = state.currentDb - radarBaselineDb
                    val warmth = ((delta + 2f) / 18f).coerceIn(0f, 1f)
                    val animatedWarmth by animateFloatAsState(
                        targetValue = warmth,
                        animationSpec = tween(120),
                        label = "radarWarmth"
                    )
                    val radarColor = when {
                        animatedWarmth > 0.72f -> RoseAlert
                        animatedWarmth > 0.4f -> AmberAccent
                        else -> CyanAccent
                    }
                    val statusLabel = when {
                        animatedWarmth > 0.75f -> "VERY HOT — Right at source!"
                        animatedWarmth > 0.45f -> "WARMER — Getting closer"
                        else -> "COLD — Keep moving slowly"
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(120.dp)) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val maxR = size.minDimension / 2f
                            drawCircle(
                                color = SlateBorder,
                                radius = maxR,
                                center = center,
                                style = Stroke(width = 3f)
                            )
                            drawCircle(
                                color = radarColor.copy(alpha = 0.25f),
                                radius = (maxR * animatedWarmth).coerceAtLeast(16f),
                                center = center
                            )
                            drawCircle(
                                color = radarColor,
                                radius = (maxR * animatedWarmth * 0.45f).coerceAtLeast(8f),
                                center = center
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(statusLabel, color = radarColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        OutlinedButton(
                            onClick = { if (state.currentDb > 0f) radarBaselineDb = state.currentDb },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Set Baseline", fontSize = 11.sp, color = TextPrimary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Vibration Proximity Pulse", color = TextSecondary, fontSize = 13.sp)
                        Switch(
                            checked = hapticsEnabled,
                            onCheckedChange = { hapticsEnabled = it }
                        )
                    }
                } else {
                    Text(
                        text = "Walk slowly around a room with Radar enabled to pinpoint the exact spot where a noise peaks.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // Calibration Offset Slider
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SlateBorder, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Text("Mic Calibration Offset", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = String.format("%+.1f dB", calibrationOffset),
                        color = CyanAccent,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = calibrationOffset,
                    onValueChange = { calibrationOffset = it },
                    valueRange = -10f..10f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyanAccent,
                        activeTrackColor = CyanAccent,
                        inactiveTrackColor = SlateSurface
                    )
                )
            }
        }
    }
}

@Composable
private fun PeakStatChip(
    label: String,
    value: Float,
    active: Boolean,
    highlight: Color = TextPrimary
) {
    Column(
        modifier = Modifier
            .background(SlateSurface, RoundedCornerShape(12.dp))
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = TextSecondary, fontSize = 10.sp, letterSpacing = 1.sp)
        Text(
            text = if (active) String.format("%.1f", value) else "--.-",
            color = highlight,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun PermissionRequiredCard(onRequestMicPermission: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SlateCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, AmberAccent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MicOff,
                contentDescription = null,
                tint = AmberAccent,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = "Microphone Access Needed",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "AcousticLab needs microphone permission strictly to calculate real-time decibel levels, frequency spectrum bars, and run local mic playback checks. No audio leaves your device.",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = onRequestMicPermission,
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color(0xFF041E24)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null)
                Spacer(modifier = Modifier.size(6.dp))
                Text("Allow Microphone", fontWeight = FontWeight.Bold)
            }
        }
    }
}
