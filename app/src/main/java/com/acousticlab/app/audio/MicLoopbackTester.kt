package com.acousticlab.app.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder

enum class LoopbackPhase {
    IDLE, RECORDING, PLAYING
}

class MicLoopbackTester(private val sampleRate: Int = 44100) {
    @Volatile private var active = false
    private var thread: Thread? = null

    @SuppressLint("MissingPermission")
    fun runTest(
        durationSeconds: Int = 3,
        onPhaseChange: (LoopbackPhase, Float) -> Unit
    ) {
        if (active) return
        active = true

        thread = Thread {
            val totalSamples = sampleRate * durationSeconds
            val recordedData = ShortArray(totalSamples)

            val minRecBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecBuf
            )

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                active = false
                onPhaseChange(LoopbackPhase.IDLE, 0f)
                return@Thread
            }

            onPhaseChange(LoopbackPhase.RECORDING, 0f)
            recorder.startRecording()

            var offset = 0
            val chunk = 1024
            while (active && offset < totalSamples) {
                val toRead = (totalSamples - offset).coerceAtMost(chunk)
                val read = recorder.read(recordedData, offset, toRead)
                if (read > 0) {
                    offset += read
                    onPhaseChange(LoopbackPhase.RECORDING, offset.toFloat() / totalSamples)
                }
            }

            try {
                recorder.stop()
            } catch (_: IllegalStateException) {
            }
            recorder.release()

            if (!active) {
                onPhaseChange(LoopbackPhase.IDLE, 0f)
                return@Thread
            }

            val minPlayBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minPlayBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            onPhaseChange(LoopbackPhase.PLAYING, 0f)
            track.play()

            var playOffset = 0
            while (active && playOffset < offset) {
                val toWrite = (offset - playOffset).coerceAtMost(chunk)
                val written = track.write(recordedData, playOffset, toWrite)
                if (written > 0) {
                    playOffset += written
                    onPhaseChange(LoopbackPhase.PLAYING, playOffset.toFloat() / offset)
                }
            }

            try {
                track.stop()
            } catch (_: IllegalStateException) {
            }
            track.release()
            active = false
            onPhaseChange(LoopbackPhase.IDLE, 0f)
        }.apply {
            name = "MicLoopbackThread"
            start()
        }
    }

    fun cancel() {
        active = false
        try {
            thread?.join(300)
        } catch (_: InterruptedException) {
        }
        thread = null
    }
}
