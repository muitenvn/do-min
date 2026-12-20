package com.example.game.data

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Zero-dependency synthesized retro sound effects (no external audio files or permissions).
 */
class SoundFeedback {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  fun playReveal() = playToneSequence(listOf(Tone(520.0, 28, 0.14)))

  fun playFlag(added: Boolean) = playToneSequence(
    if (added) listOf(Tone(680.0, 32, 0.14))
    else listOf(Tone(420.0, 28, 0.12))
  )

  fun playWin() = playToneSequence(
    listOf(
      Tone(523.25, 65, 0.18),
      Tone(659.25, 65, 0.18),
      Tone(783.99, 80, 0.18),
      Tone(1046.5, 130, 0.20),
    )
  )

  fun playBoom() = playToneSequence(
    listOf(
      Tone(180.0, 90, 0.24),
      Tone(110.0, 140, 0.24),
    )
  )

  fun playShield() = playToneSequence(
    listOf(
      Tone(310.0, 60, 0.20),
      Tone(220.0, 90, 0.18),
    )
  )

  private data class Tone(val freqHz: Double, val durationMs: Int, val volume: Double)

  private fun playToneSequence(tones: List<Tone>) {
    scope.launch {
      runCatching {
        val sampleRate = 22050
        val totalSamples = tones.sumOf { (sampleRate * it.durationMs) / 1000 }
        val pcm = ShortArray(totalSamples)
        var cursor = 0
        for (tone in tones) {
          val count = (sampleRate * tone.durationMs) / 1000
          for (i in 0 until count) {
            val env = when {
              i < 120 -> i / 120.0
              i > count - 200 -> (count - i).coerceAtLeast(0) / 200.0
              else -> 1.0
            }
            val sample = sin(2.0 * PI * tone.freqHz * i / sampleRate) * tone.volume * env
            pcm[cursor++] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
          }
        }
        val attrs = AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_GAME)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
        val format = AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(sampleRate)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
        val track = AudioTrack.Builder()
          .setAudioAttributes(attrs)
          .setAudioFormat(format)
          .setBufferSizeInBytes(pcm.size * 2)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()
        track.write(pcm, 0, pcm.size)
        track.play()
        val totalMs = tones.sumOf { it.durationMs }.toLong() + 40L
        Thread.sleep(totalMs)
        track.release()
      }
    }
  }
}
