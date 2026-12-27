package com.acousticlab.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.sin

enum class ChannelMode {
    LEFT, RIGHT, BOTH
}

enum class PolarityMode {
    IN_PHASE, OUT_OF_PHASE
}

enum class WaveformType {
    SINE, TRIANGLE, SQUARE
}

class AudioSynthesizer(private val sampleRate: Int = 48000) {
    @Volatile var frequency: Double = 440.0
    @Volatile var amplitude: Double = 0.5
    @Volatile var channelMode: ChannelMode = ChannelMode.BOTH
    @Volatile var polarityMode: PolarityMode = PolarityMode.IN_PHASE
    @Volatile var waveform: WaveformType = WaveformType.SINE
    @Volatile var isSweeping: Boolean = false
    @Volatile var sweepStartHz: Double = 20.0
    @Volatile var sweepEndHz: Double = 20000.0
    @Volatile var sweepDurationSec: Double = 8.0

    @Volatile private var running = false
    private var thread: Thread? = null
    private var phase = 0.0
    private var sweepElapsedSamples = 0L

    val isPlaying: Boolean
        get() = running

    fun start(onSweepFreqUpdate: ((Double) -> Unit)? = null) {
        if (running) return
        running = true
        sweepElapsedSamples = 0L

        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        track.play()

        thread = Thread {
            val frameCount = (minBufBytes / 4).coerceAtLeast(256)
            val buffer = ShortArray(frameCount * 2)
            var currentGain = 0.0
            val fadeStep = 1.0 / (sampleRate * 0.018) // 18ms soft ramp

            while (running) {
                val targetAmp = if (frequency > 4000.0) (amplitude * 0.72) else amplitude
                val sweepTotalSamples = (sweepDurationSec * sampleRate).coerceAtLeast(1.0)

                for (i in 0 until frameCount) {
                    val activeFreq = if (isSweeping) {
                        val progress = (sweepElapsedSamples % sweepTotalSamples.toLong()).toDouble() / sweepTotalSamples
                        val logStart = ln(sweepStartHz.coerceAtLeast(20.0))
                        val logEnd = ln(sweepEndHz.coerceAtLeast(25.0))
                        val f = exp(logStart + (logEnd - logStart) * progress)
                        sweepElapsedSamples++
                        if (i == 0) onSweepFreqUpdate?.invoke(f)
                        f
                    } else {
                        frequency.coerceIn(20.0, 20000.0)
                    }

                    currentGain += (targetAmp - currentGain).coerceIn(-fadeStep, fadeStep)

                    val raw = when (waveform) {
                        WaveformType.SINE -> sin(phase)
                        WaveformType.TRIANGLE -> (2.0 / PI) * asin(sin(phase))
                        WaveformType.SQUARE -> if (sin(phase) >= 0.0) 0.7 else -0.7
                    }

                    val scaled = raw * currentGain
                    val leftSample = when (channelMode) {
                        ChannelMode.LEFT, ChannelMode.BOTH -> scaled
                        ChannelMode.RIGHT -> 0.0
                    }
                    val rightBase = when (channelMode) {
                        ChannelMode.RIGHT, ChannelMode.BOTH -> scaled
                        ChannelMode.LEFT -> 0.0
                    }
                    val rightSample = if (polarityMode == PolarityMode.OUT_OF_PHASE && channelMode == ChannelMode.BOTH) {
                        -rightBase
                    } else {
                        rightBase
                    }

                    buffer[i * 2] = (leftSample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
                    buffer[i * 2 + 1] = (rightSample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()

                    phase += (2.0 * PI * activeFreq) / sampleRate
                    if (phase >= 2.0 * PI) phase -= 2.0 * PI
                }

                track.write(buffer, 0, buffer.size)
            }

            try {
                track.stop()
            } catch (_: IllegalStateException) {
            }
            track.release()
        }.apply {
            name = "AcousticSynthThread"
            start()
        }
    }

    fun stop() {
        running = false
        isSweeping = false
        try {
            thread?.join(300)
        } catch (_: InterruptedException) {
        }
        thread = null
    }
}
