package vn.natfuticket.gate.feature.checkin

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import vn.natfuticket.gate.core.ApiFailure

enum class GateOutcome {
    ACCEPTED, USED, REJECTED, UNCERTAIN;

    companion object {
        fun failure(e: Exception): GateOutcome = when {
            e !is ApiFailure || e.status == 0 || e.status >= 500 || e.status == 408 -> UNCERTAIN
            e.status == 409 && e.message.orEmpty().contains("đã được check-in", true) -> USED
            else -> REJECTED
        }
    }
}

// Only the server response triggers feedback. Decoding a QR never implies admission.
@Suppress("DEPRECATION")
internal class GateFeedback(context: Context) {
    private val motor = context.getSystemService(Vibrator::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private var tones: ToneGenerator? = null

    fun play(outcome: GateOutcome, sound: Boolean, vibrate: Boolean) {
        val pattern = when (outcome) {
            GateOutcome.ACCEPTED -> longArrayOf(0, 85)
            GateOutcome.USED -> longArrayOf(0, 90, 100, 90)
            GateOutcome.REJECTED -> longArrayOf(0, 380)
            GateOutcome.UNCERTAIN -> longArrayOf(0, 65, 80, 65, 80, 65)
        }
        if (vibrate && motor?.hasVibrator() == true) runCatching {
            motor.vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
        if (sound && audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL) runCatching {
            val tone = when (outcome) {
                GateOutcome.ACCEPTED -> ToneGenerator.TONE_PROP_BEEP
                GateOutcome.USED -> ToneGenerator.TONE_PROP_BEEP2
                GateOutcome.REJECTED -> ToneGenerator.TONE_PROP_NACK
                GateOutcome.UNCERTAIN -> ToneGenerator.TONE_PROP_PROMPT
            }
            val player = tones ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85).also { tones = it }
            player.startTone(tone, 450)
        }
    }

    fun release() {
        tones?.release()
        tones = null
    }
}
