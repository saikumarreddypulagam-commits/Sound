package com.acousticlab.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acousticlab.app.audio.AudioSynthesizer
import com.acousticlab.app.audio.ChannelMode
import com.acousticlab.app.audio.LoopbackPhase
import com.acousticlab.app.audio.MicLoopbackTester
import com.acousticlab.app.audio.PolarityMode
import com.acousticlab.app.ui.theme.AmberAccent
import com.acousticlab.app.ui.theme.CyanAccent
import com.acousticlab.app.ui.theme.EmeraldPass
import com.acousticlab.app.ui.theme.RoseAlert
import com.acousticlab.app.ui.theme.SlateBorder
import com.acousticlab.app.ui.theme.SlateCard
import com.acousticlab.app.ui.theme.SlateSurface
import com.acousticlab.app.ui.theme.TextPrimary
import com.acousticlab.app.ui.theme.TextSecondary
import kotlin.math.exp
import kotlin.math.ln

private data class WizardStep(
    val title: String,
    val instruction: String,
    val channel: ChannelMode,
    val freqHz: Double,
    val polarity: PolarityMode = PolarityMode.IN_PHASE,
    val isSweep: Boolean = false
)

private val QuickWizardSteps = listOf(
    WizardStep("Left Channel", "Verify sound plays clearly only in your LEFT earbud or speaker.", ChannelMode.LEFT, 440.0),
    WizardStep("Right Channel", "Verify sound plays clearly only in your RIGHT earbud or speaker.", ChannelMode.RIGHT, 440.0),
    WizardStep("Sub-Bass Check", "Listen at 45 Hz for rattling, cracking, or loose drivers.", ChannelMode.BOTH, 45.0),
    WizardStep("Vocal Midrange", "Check if 1,000 Hz tone sounds balanced and centered.", ChannelMode.BOTH, 1000.0),
    WizardStep("High Treble", "Check crispness at 10,000 Hz without harsh distortion.", ChannelMode.BOTH, 10000.0),
    WizardStep("Stereo Phase", "Compare out-of-phase sound—it should feel wider or hollow.", ChannelMode.BOTH, 300.0, PolarityMode.OUT_OF_PHASE)
)

@Composable
fun AudioCheckScreen(
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit
) {
    val synth = remember { AudioSynthesizer() }
    val loopback = remember { MicLoopbackTester() }

    var isPlaying by remember { mutableStateOf(false) }
    var activeChannel by remember { mutableStateOf(ChannelMode.BOTH) }
    var activePolarity by remember { mutableStateOf(PolarityMode.IN_PHASE) }
    var sliderPos by remember { mutableFloatStateOf(0.45f) } // 0..1 logarithmic
    var currentFreq by remember { mutableDoubleStateOf(440.0) }
    var isSweeping by remember { mutableStateOf(false) }

    var wizardIndex by remember { mutableIntStateOf(0) }
    var wizardFinished by remember { mutableStateOf(false) }
    val wizardResults = remember { mutableStateMapOf<Int, Boolean>() }

    var loopbackPhase by remember { mutableStateOf(LoopbackPhase.IDLE) }
    var loopbackProgress by remember { mutableFloatStateOf(0f) }

    fun stopSynth() {
        synth.stop()
        isPlaying = false
        isSweeping = false
    }

    fun playTone(freq: Double, channel: ChannelMode, polarity: PolarityMode = PolarityMode.IN_PHASE, sweep: Boolean = false) {
        stopSynth()
        activeChannel = channel
        activePolarity = polarity
        currentFreq = freq
        isSweeping = sweep
        synth.frequency = freq
        synth.channelMode = channel
        synth.polarityMode = polarity
        synth.isSweeping = sweep
        sliderPos = freqToLogPos(freq)
        isPlaying = true
        synth.start { updatedFreq ->
            currentFreq = updatedFreq
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            synth.stop()
            loopback.cancel()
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
            text = "Earbuds & Speaker Check",
            style = MaterialTheme.typography.headlineMedium
        )

        // Guided Quick Test Wizard
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CyanAccent.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Guided Quick Test", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (wizardFinished) "Complete" else "Step ${wizardIndex + 1}/${QuickWizardSteps.size}",
                        color = CyanAccent,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (!wizardFinished) {
                    val step = QuickWizardSteps[wizardIndex]
                    LinearProgressIndicator(
                        progress = { (wizardIndex + 1).toFloat() / QuickWizardSteps.size },
                        color = CyanAccent,
                        trackColor = SlateSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                    Text(step.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(step.instruction, style = MaterialTheme.typography.bodyMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                playTone(step.freqHz, step.channel, step.polarity, step.isSweep)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color(0xFF041E24)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Play Test", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                stopSynth()
                                wizardResults[wizardIndex] = true
                                if (wizardIndex < QuickWizardSteps.lastIndex) wizardIndex++ else wizardFinished = true
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldPass, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Pass", color = EmeraldPass, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                stopSynth()
                                wizardResults[wizardIndex] = false
                                if (wizardIndex < QuickWizardSteps.lastIndex) wizardIndex++ else wizardFinished = true
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Issue", color = RoseAlert, fontSize = 13.sp)
                        }
                    }
                } else {
                    val passed = wizardResults.values.count { it }
                    Text(
                        text = "$passed of ${QuickWizardSteps.size} checks passed",
                        color = if (passed == QuickWizardSteps.size) EmeraldPass else AmberAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = if (passed == QuickWizardSteps.size) {
                            "Stereo balance, bass, treble, and phase imaging all responded cleanly."
                        } else {
                            "One or more checks were flagged. Re-test individually using the manual tools below."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(
                        onClick = {
                            wizardResults.clear()
                            wizardIndex = 0
                            wizardFinished = false
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Restart Wizard", color = TextPrimary)
                    }
                }
            }
        }

        // Interactive Left / Right / Center Stereo Channel Visualizer
        val leftColor by animateColorAsState(
            targetValue = if (isPlaying && (activeChannel == ChannelMode.LEFT || activeChannel == ChannelMode.BOTH)) CyanAccent else SlateBorder,
            label = "leftGlow"
        )
        val rightColor by animateColorAsState(
            targetValue = if (isPlaying && (activeChannel == ChannelMode.RIGHT || activeChannel == ChannelMode.BOTH)) AmberAccent else SlateBorder,
            label = "rightGlow"
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SlateBorder, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Interactive Stereo Check",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth()
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                ) {
                    val centerX = size.width / 2f
                    val arcWidth = 130.dp.toPx()
                    val arcHeight = 80.dp.toPx()
                    drawArc(
                        color = SlateBorder,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(centerX - arcWidth / 2f, 12f),
                        size = Size(arcWidth, arcHeight),
                        style = Stroke(width = 10f)
                    )
                    // Left ear cup
                    drawRoundRect(
                        color = leftColor,
                        topLeft = Offset(centerX - arcWidth / 2f - 16f, 44f),
                        size = Size(32f, 48f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    // Right ear cup
                    drawRoundRect(
                        color = rightColor,
                        topLeft = Offset(centerX + arcWidth / 2f - 16f, 44f),
                        size = Size(32f, 48f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChannelButton(
                        label = "Left",
                        selected = isPlaying && activeChannel == ChannelMode.LEFT,
                        accent = CyanAccent,
                        modifier = Modifier.weight(1f),
                        onClick = { playTone(currentFreq, ChannelMode.LEFT, PolarityMode.IN_PHASE) }
                    )
                    ChannelButton(
                        label = "Center",
                        selected = isPlaying && activeChannel == ChannelMode.BOTH && activePolarity == PolarityMode.IN_PHASE,
                        accent = EmeraldPass,
                        modifier = Modifier.weight(1f),
                        onClick = { playTone(currentFreq, ChannelMode.BOTH, PolarityMode.IN_PHASE) }
                    )
                    ChannelButton(
                        label = "Right",
                        selected = isPlaying && activeChannel == ChannelMode.RIGHT,
                        accent = AmberAccent,
                        modifier = Modifier.weight(1f),
                        onClick = { playTone(currentFreq, ChannelMode.RIGHT, PolarityMode.IN_PHASE) }
                    )
                }

                // Driver Phase / Polarity Check
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activePolarity == PolarityMode.IN_PHASE,
                        onClick = { playTone(250.0, ChannelMode.BOTH, PolarityMode.IN_PHASE) },
                        label = { Text("In-Phase (Normal)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPass.copy(alpha = 0.2f),
                            selectedLabelColor = EmeraldPass
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = activePolarity == PolarityMode.OUT_OF_PHASE,
                        onClick = { playTone(250.0, ChannelMode.BOTH, PolarityMode.OUT_OF_PHASE) },
                        label = { Text("Out-of-Phase (180°)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RoseAlert.copy(alpha = 0.2f),
                            selectedLabelColor = RoseAlert
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Frequency Sweep & Bass/Treble Presets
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
                    Text("Frequency & Sweep Lab", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (isSweeping) "SWEEP" else String.format("%.0f Hz", currentFreq),
                        color = CyanAccent,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Slider(
                    value = sliderPos,
                    onValueChange = { pos ->
                        sliderPos = pos
                        val f = logPosToFreq(pos)
                        currentFreq = f
                        isSweeping = false
                        synth.isSweeping = false
                        synth.frequency = f
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyanAccent,
                        activeTrackColor = CyanAccent,
                        inactiveTrackColor = SlateSurface
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("20 Hz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("250 Hz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("1 kHz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("5 kHz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("20 kHz", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PresetChip("Sub-Bass 45Hz", Modifier.weight(1f)) {
                        playTone(45.0, activeChannel, activePolarity, sweep = false)
                    }
                    PresetChip("Vocal 1kHz", Modifier.weight(1f)) {
                        playTone(1000.0, activeChannel, activePolarity, sweep = false)
                    }
                    PresetChip("Treble 12kHz", Modifier.weight(1f)) {
                        playTone(12000.0, activeChannel, activePolarity, sweep = false)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isPlaying && isSweeping) stopSynth() else playTone(20.0, activeChannel, activePolarity, sweep = true)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = Color(0xFF281700)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isPlaying && isSweeping) "Stop Sweep" else "20Hz–20kHz Sweep", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            if (isPlaying) stopSynth() else playTone(currentFreq, activeChannel, activePolarity, sweep = false)
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = TextPrimary
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (isPlaying) "Stop" else "Play", color = TextPrimary)
                    }
                }
            }
        }

        // Mic & Latency Loopback Test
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = CyanAccent)
                    Text("Earbud Mic Loopback Check", style = MaterialTheme.typography.titleMedium)
                }

                Text(
                    text = "Records a quick 3-second voice sample and plays it straight back so you can check earbud mic clarity.",
                    style = MaterialTheme.typography.bodyMedium
                )

                if (loopbackPhase != LoopbackPhase.IDLE) {
                    LinearProgressIndicator(
                        progress = { loopbackProgress },
                        color = if (loopbackPhase == LoopbackPhase.RECORDING) RoseAlert else EmeraldPass,
                        trackColor = SlateSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                    Text(
                        text = if (loopbackPhase == LoopbackPhase.RECORDING) "Recording... speak now" else "Playing back your recording...",
                        color = if (loopbackPhase == LoopbackPhase.RECORDING) RoseAlert else EmeraldPass,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        if (!hasMicPermission) {
                            onRequestMicPermission()
                        } else if (loopbackPhase == LoopbackPhase.IDLE) {
                            stopSynth()
                            loopback.runTest(3) { phase, progress ->
                                loopbackPhase = phase
                                loopbackProgress = progress
                            }
                        } else {
                            loopback.cancel()
                            loopbackPhase = LoopbackPhase.IDLE
                            loopbackProgress = 0f
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (loopbackPhase == LoopbackPhase.IDLE) CyanAccent else RoseAlert,
                        contentColor = if (loopbackPhase == LoopbackPhase.IDLE) Color(0xFF041E24) else Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            !hasMicPermission -> "Grant Mic Permission"
                            loopbackPhase == LoopbackPhase.IDLE -> "Start 3s Record & Playback"
                            else -> "Cancel Test"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelButton(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) accent else SlateSurface,
            contentColor = if (selected) Color(0xFF041E24) else TextPrimary
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun PresetChip(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Text(label, fontSize = 11.sp, color = TextPrimary, maxLines = 1)
    }
}

private fun logPosToFreq(pos: Float): Double {
    val minLog = ln(20.0)
    val maxLog = ln(20000.0)
    return exp(minLog + (maxLog - minLog) * pos.coerceIn(0f, 1f))
}

private fun freqToLogPos(freq: Double): Float {
    val minLog = ln(20.0)
    val maxLog = ln(20000.0)
    return ((ln(freq.coerceIn(20.0, 20000.0)) - minLog) / (maxLog - minLog)).toFloat()
}
