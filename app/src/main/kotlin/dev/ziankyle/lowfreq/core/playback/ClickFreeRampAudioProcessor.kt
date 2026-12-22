package dev.ziankyle.lowfreq.core.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Zero-allocation PCM-16 audio processor that eliminates click/pop transients on track start,
 * seek, skip, and resume while preserving clean inter-sample headroom (-0.5 dB).
 *
 * - On every flush (start/seek/skip), applies a sample-accurate 12ms raised-cosine fade-in
 *   directly in PCM space (no choppy Binder IPC volume stepping).
 * - Scales full-scale peaks by 0.944 (-0.5 dB) so hot 0 dBFS masters never clip 16-bit mixers.
 */
@UnstableApi
class ClickFreeRampAudioProcessor : BaseAudioProcessor() {

    private var rampTotalFrames: Int = 0
    private var rampFrameIndex: Int = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        rampTotalFrames = ((inputAudioFormat.sampleRate * RAMP_DURATION_MS) / 1000).coerceAtLeast(1)
        rampFrameIndex = 0
    }

    override fun onReset() {
        rampTotalFrames = 0
        rampFrameIndex = 0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val bytesPerFrame = channels * 2
        val frameCount = remaining / bytesPerFrame
        if (frameCount <= 0) return

        val outputBuffer = replaceOutputBuffer(frameCount * bytesPerFrame)
        val total = rampTotalFrames

        for (frame in 0 until frameCount) {
            val gain = if (rampFrameIndex < total) {
                val progress = rampFrameIndex.toDouble() / total.toDouble()
                val raisedCosine = 0.5 * (1.0 - cos(PI * progress))
                rampFrameIndex++
                (raisedCosine * HEADROOM_GAIN).toFloat()
            } else {
                HEADROOM_GAIN
            }

            for (ch in 0 until channels) {
                val sample = inputBuffer.short
                val scaled = (sample * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outputBuffer.putShort(scaled.toShort())
            }
        }

        // Preserve any stray partial frame bytes if present
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }

    companion object {
        private const val RAMP_DURATION_MS = 12
        private const val HEADROOM_GAIN = 0.944f // -0.5 dB inter-sample clipping headroom
    }
}
