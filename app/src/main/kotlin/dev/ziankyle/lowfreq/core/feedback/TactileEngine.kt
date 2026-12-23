package dev.ziankyle.lowfreq.core.feedback

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/**
 * Pure native Android hardware haptics engine.
 * Deliberately avoids spawning secondary AudioTrack instances so Android's AudioFlinger
 * mixer never glitches, resamples, or pops against ExoPlayer's music stream.
 */
class TactileEngine(private val view: View) {

    /** Whisper-light detent for tabs, mood chips, track taps, lyrics seek, and scrubber ticks. */
    fun tick() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(code)
    }

    /** Crisp mechanical detent for play/pause, swipe-to-skip, and Void/Paper switch. */
    fun click() {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    /** Positive tactile confirmation for likes, downloads queued, and playlist saves. */
    fun confirm() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        view.performHapticFeedback(code)
    }

    /** Subtle tactile settle on cold-launch logo emergence. */
    fun introSettle() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Distinct tactile delete/remove cue. */
    fun remove() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }
}

val LocalTactile = staticCompositionLocalOf<TactileEngine?> { null }

@Composable
fun ProvideTactileEngine(
    @Suppress("UNUSED_PARAMETER") isMusicPlaying: () -> Boolean,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val engine = remember(view) { TactileEngine(view) }
    CompositionLocalProvider(LocalTactile provides if (enabled) engine else null, content = content)
}
