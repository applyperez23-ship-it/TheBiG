package com.example.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural referee audio engine (zero external audio asset files needed):
 * - Start / Resume whistle (short bright pea-whistle trill)
 * - Goal whistle + ~1.5s filtered crowd celebration cheer with smooth fade-out
 * - End of half / full-time double/triple whistle
 */
object RefereeAudioManager {

    private const val SAMPLE_RATE = 22050

    fun playKickoffWhistle() {
        playAsync {
            val samples = synthesizeWhistle(durationMs = 420, baseFreq = 2650.0, trillHz = 34.0)
            playPcm(samples)
        }
    }

    fun playEndPeriodWhistle() {
        playAsync {
            val short1 = synthesizeWhistle(220, 2600.0, 32.0)
            val gap = ShortArray(SAMPLE_RATE / 8)
            val long2 = synthesizeWhistle(680, 2550.0, 30.0)
            val combined = ShortArray(short1.size + gap.size + long2.size)
            System.arraycopy(short1, 0, combined, 0, short1.size)
            System.arraycopy(gap, 0, combined, short1.size, gap.size)
            System.arraycopy(long2, 0, combined, short1.size + gap.size, long2.size)
            playPcm(combined)
        }
    }

    fun playGoalCelebration() {
        playAsync {
            val whistle = synthesizeWhistle(durationMs = 260, baseFreq = 2780.0, trillHz = 36.0)
            val cheer = synthesizeCrowdCheer(durationMs = 1550)
            val total = ShortArray(whistle.size + cheer.size)
            System.arraycopy(whistle, 0, total, 0, whistle.size)
            System.arraycopy(cheer, 0, total, whistle.size, cheer.size)
            playPcm(total)
        }
    }

    private fun synthesizeWhistle(durationMs: Int, baseFreq: Double, trillHz: Double): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / count
            val attack = (i.toDouble() / (SAMPLE_RATE * 0.015)).coerceIn(0.0, 1.0)
            val release = ((1.0 - progress) / 0.08).coerceIn(0.0, 1.0)
            val env = attack * release
            val mod = 1.0 + 0.035 * sin(2.0 * PI * trillHz * t)
            val wave = sin(2.0 * PI * baseFreq * mod * t) * 0.68 +
                sin(2.0 * PI * baseFreq * 2.0 * t) * 0.14
            out[i] = (wave * env * Short.MAX_VALUE * 0.72).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthesizeCrowdCheer(durationMs: Int): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val rng = Random(42)
        var lp1 = 0.0
        var lp2 = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / count
            val attack = (t / 0.12).coerceIn(0.0, 1.0)
            val fadeOut = if (p > 0.55) exp(-(p - 0.55) * 6.5) else 1.0
            val white = rng.nextDouble(-1.0, 1.0)
            // Warm band-limited stadium roar using two cascaded low-pass filters
            lp1 += 0.18 * (white - lp1)
            lp2 += 0.09 * (lp1 - lp2)
            val swell = 0.75 + 0.25 * sin(2.0 * PI * 3.5 * t)
            val sample = (lp2 * 2.8 * swell * attack * fadeOut)
            out[i] = (sample * Short.MAX_VALUE * 0.65).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun playAsync(block: () -> Unit) {
        Thread {
            try {
                block()
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun playPcm(samples: ShortArray) {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(samples.size * 2)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep((samples.size * 1000L) / SAMPLE_RATE + 120L)
        } finally {
            try {
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
        }
    }
}
