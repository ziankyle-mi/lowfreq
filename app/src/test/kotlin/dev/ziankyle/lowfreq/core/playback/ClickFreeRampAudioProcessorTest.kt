package dev.ziankyle.lowfreq.core.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@OptIn(UnstableApi::class)
class ClickFreeRampAudioProcessorTest {

    @Test
    fun `applies monotonic raised-cosine ramp from zero to headroom without clipping`() {
        val processor = ClickFreeRampAudioProcessor()
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        val configured = processor.configure(format)
        assertEquals(format, configured)
        processor.flush()

        // 1000 stereo frames (~20.8ms at 48kHz — covers full 12ms ramp + steady state)
        val frameCount = 1000
        val input = ByteBuffer.allocateDirect(frameCount * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frameCount) {
            input.putShort(Short.MAX_VALUE)
            input.putShort(Short.MAX_VALUE)
        }
        input.flip()

        processor.queueInput(input)
        val output = processor.output
        assertEquals(frameCount * 4, output.remaining())

        val samplesL = IntArray(frameCount)
        for (i in 0 until frameCount) {
            samplesL[i] = output.short.toInt()
            output.short // right channel
        }

        // First sample starts at silence (0) -> zero DC step pop
        assertEquals(0, samplesL[0])
        // Mid-ramp is strictly rising
        assertTrue(samplesL[288] in 10_000..20_000)
        // Steady state after 12ms (576 frames) stays cleanly below full scale (-0.5 dB headroom)
        assertTrue(samplesL[900] in 30_800..31_100)
        // Non-decreasing across entire ramp
        for (i in 1 until frameCount) {
            assertTrue("sample[$i]=${samplesL[i]} < sample[${i - 1}]=${samplesL[i - 1]}", samplesL[i] >= samplesL[i - 1])
        }
    }
}
