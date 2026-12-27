package com.acousticlab.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sqrt

data class NoiseHint(
    val bandLabel: String,
    val title: String,
    val suggestion: String
)

data class AnalyzerState(
    val isRunning: Boolean = false,
    val currentDb: Float = 0f,
    val minDb: Float = 0f,
    val avgDb: Float = 0f,
    val maxDb: Float = 0f,
    val peakFrequencyHz: Float = 0f,
    val spectrumBins: List<Float> = List(48) { 0f },
    val classification: NoiseHint = NoiseHint(
        bandLabel = "Idle",
        title = "Ready to scan",
        suggestion = "Tap Start Diagnostics to analyze live room noise."
    )
)

class AudioAnalyzerEngine(
    private val sampleRate: Int = 44100,
    private val fftSize: Int = 2048
) {
    private val _state = MutableStateFlow(AnalyzerState())
    val state: StateFlow<AnalyzerState> = _state.asStateFlow()

    @Volatile var calibrationOffsetDb: Float = 0f
    @Volatile private var running = false
    private var thread: Thread? = null

    private var trackedMin = Float.MAX_VALUE
    private var trackedMax = -Float.MAX_VALUE
    private var sumDb = 0.0
    private var sampleCount = 0L

    private val hannWindow = DoubleArray(fftSize) { i ->
        0.5 * (1.0 - cos((2.0 * PI * i) / (fftSize - 1)))
    }

    fun resetPeaks() {
        trackedMin = Float.MAX_VALUE
        trackedMax = -Float.MAX_VALUE
        sumDb = 0.0
        sampleCount = 0L
        _state.value = _state.value.copy(
            minDb = 0f,
            avgDb = 0f,
            maxDb = 0f
        )
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        running = true
        resetPeaks()

        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(fftSize * 2)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuffer
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            running = false
            return
        }

        recorder.startRecording()

        thread = Thread {
            val pcm = ShortArray(fftSize)
            val real = DoubleArray(fftSize)
            val imag = DoubleArray(fftSize)
            val magnitudes = DoubleArray(fftSize / 2)
            val barCount = 48

            while (running) {
                val read = recorder.read(pcm, 0, fftSize)
                if (read <= 0) continue

                var sumSq = 0.0
                for (i in 0 until fftSize) {
                    val sample = if (i < read) pcm[i].toDouble() / Short.MAX_VALUE else 0.0
                    sumSq += sample * sample
                    real[i] = sample * hannWindow[i]
                    imag[i] = 0.0
                }

                val rms = sqrt(sumSq / read.coerceAtLeast(1))
                val dbfs = (20.0 * log10(rms.coerceAtLeast(1e-6)))
                val estimatedSpl = (dbfs + 94.0 + calibrationOffsetDb).toFloat().coerceIn(15f, 120f)

                fft(real, imag)

                var peakMag = 0.0
                var peakBin = 1
                for (bin in 1 until fftSize / 2) {
                    val mag = hypot(real[bin], imag[bin])
                    magnitudes[bin] = mag
                    if (mag > peakMag) {
                        peakMag = mag
                        peakBin = bin
                    }
                }

                val peakHz = (peakBin.toFloat() * sampleRate) / fftSize

                // Logarithmic frequency bands from 30 Hz to 16,000 Hz
                val bars = MutableList(barCount) { idx ->
                    val minLog = log10(30.0)
                    val maxLog = log10(16000.0)
                    val fLow = Math.pow(10.0, minLog + (maxLog - minLog) * (idx.toDouble() / barCount))
                    val fHigh = Math.pow(10.0, minLog + (maxLog - minLog) * ((idx + 1).toDouble() / barCount))
                    val bLow = ((fLow * fftSize) / sampleRate).toInt().coerceIn(1, fftSize / 2 - 1)
                    val bHigh = ((fHigh * fftSize) / sampleRate).toInt().coerceIn(bLow, fftSize / 2 - 1)

                    var bandMax = 0.0
                    for (b in bLow..bHigh) {
                        if (magnitudes[b] > bandMax) bandMax = magnitudes[b]
                    }
                    val normDb = ((20.0 * log10((bandMax / (fftSize * 0.15)).coerceAtLeast(1e-4))) + 72.0) / 72.0
                    normDb.toFloat().coerceIn(0f, 1f)
                }

                if (estimatedSpl < trackedMin) trackedMin = estimatedSpl
                if (estimatedSpl > trackedMax) trackedMax = estimatedSpl
                sumDb += estimatedSpl
                sampleCount++

                val avg = (sumDb / sampleCount).toFloat()
                val hint = classifyNoise(peakHz, estimatedSpl)

                _state.value = AnalyzerState(
                    isRunning = true,
                    currentDb = estimatedSpl,
                    minDb = trackedMin,
                    avgDb = avg,
                    maxDb = trackedMax,
                    peakFrequencyHz = peakHz,
                    spectrumBins = bars,
                    classification = hint
                )
            }

            try {
                recorder.stop()
            } catch (_: IllegalStateException) {
            }
            recorder.release()
            _state.value = _state.value.copy(isRunning = false)
        }.apply {
            name = "AcousticAnalyzerThread"
            start()
        }
    }

    fun stop() {
        running = false
        try {
            thread?.join(300)
        } catch (_: InterruptedException) {
        }
        thread = null
        _state.value = _state.value.copy(isRunning = false)
    }

    private fun classifyNoise(peakHz: Float, splDb: Float): NoiseHint {
        if (splDb < 34f) {
            return NoiseHint(
                bandLabel = "Quiet Floor",
                title = "Low ambient noise",
                suggestion = "Room is very quiet. Move closer to the suspect appliance to pick up a stronger peak."
            )
        }
        return when {
            peakHz in 42f..68f -> NoiseHint(
                bandLabel = "50/60 Hz Band",
                title = "Low-frequency electrical hum",
                suggestion = "Check AC mains hum, transformers, inverters, fridge compressors, or power strips."
            )
            peakHz < 180f -> NoiseHint(
                bandLabel = "Sub / Low Hum",
                title = "Motor or structural rumble",
                suggestion = "Typical of ceiling fans, HVAC units, washing machines, water pumps, or outside traffic."
            )
            peakHz < 1200f -> NoiseHint(
                bandLabel = "Midrange",
                title = "Mechanical buzz or voice band",
                suggestion = "Check loose fan blades, rattling panels, cabinet vibrations, or room acoustics."
            )
            peakHz < 4500f -> NoiseHint(
                bandLabel = "Upper Mid",
                title = "Bearing wear or airflow hiss",
                suggestion = "Often caused by worn cooling fans, air leaks, pipe whistling, or sharp resonances."
            )
            else -> NoiseHint(
                bandLabel = "High Frequency",
                title = "Coil whine or electronic squeal",
                suggestion = "Check laptop/phone chargers, SMPS adapters, monitors, LED drivers, or faulty fans."
            )
        }
    }

    private fun fft(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenR = cos(ang)
            val wlenI = kotlin.math.sin(ang)
            var i = 0
            while (i < n) {
                var wr = 1.0
                var wi = 0.0
                for (k in 0 until len / 2) {
                    val ur = real[i + k]
                    val ui = imag[i + k]
                    val vr = real[i + k + len / 2] * wr - imag[i + k + len / 2] * wi
                    val vi = real[i + k + len / 2] * wi + imag[i + k + len / 2] * wr
                    real[i + k] = ur + vr
                    imag[i + k] = ui + vi
                    real[i + k + len / 2] = ur - vr
                    imag[i + k + len / 2] = ui - vi
                    val nextWr = wr * wlenR - wi * wlenI
                    wi = wr * wlenI + wi * wlenR
                    wr = nextWr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
