package com.softyfy.app.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Passthrough processor that reports PCM energy to [HapticsController].
 * It never modifies audio and never throws into the playback pipeline.
 */
class PlaybackHapticAudioProcessor(
    private val onLevel: (rms: Float) -> Unit,
) : BaseAudioProcessor() {

    private var bytesPerSample = 2
    private var channelCount = 1

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        bytesPerSample = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT -> 4
            C.ENCODING_PCM_FLOAT -> 4
            else -> 2
        }
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        return if (
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        ) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        try {
            reportLevel(inputBuffer.asReadOnlyBuffer())
        } catch (_: Throwable) {
            // Never interrupt audio playback.
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    private fun reportLevel(buffer: ByteBuffer) {
        val format = inputAudioFormat
        if (format.encoding == AudioProcessor.AudioFormat.NOT_SET.encoding) return
        when (format.encoding) {
            C.ENCODING_PCM_16BIT -> reportPcm16(buffer)
            C.ENCODING_PCM_FLOAT -> reportPcmFloat(buffer)
            else -> Unit
        }
    }

    private fun reportPcm16(buffer: ByteBuffer) {
        val samples = buffer.remaining() / 2
        if (samples <= 0) return
        // Sample at most ~200 points per buffer to keep playback thread cheap.
        val step = (samples / 200).coerceAtLeast(1)
        var sum = 0.0
        var count = 0
        var i = 0
        while (i < samples) {
            val idx = buffer.position() + i * 2
            if (idx + 1 >= buffer.limit()) break
            val v = buffer.getShort(idx).toInt() / 32768.0
            sum += v * v
            count++
            i += step
        }
        if (count > 0) onLevel(kotlin.math.sqrt(sum / count).toFloat())
    }

    private fun reportPcmFloat(buffer: ByteBuffer) {
        val samples = buffer.remaining() / 4
        if (samples <= 0) return
        val step = (samples / 200).coerceAtLeast(1)
        var sum = 0.0
        var count = 0
        var i = 0
        while (i < samples) {
            val idx = buffer.position() + i * 4
            if (idx + 3 >= buffer.limit()) break
            val v = buffer.getFloat(idx).toDouble()
            sum += v * v
            count++
            i += step
        }
        if (count > 0) onLevel(kotlin.math.sqrt(sum / count).toFloat().coerceIn(0f, 1f))
    }

    override fun onReset() {
        bytesPerSample = 2
        channelCount = 1
    }
}
