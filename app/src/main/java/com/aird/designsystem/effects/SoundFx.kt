package com.aird.designsystem.effects

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import com.aird.theme.ThemeStore
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.sin

/** Optional send/receive tones gated by ThemePrefs.sounds. */
object SoundFx {
    private val pool = AtomicReference<SoundPool?>(null)

    fun playSend(context: Context) = tone(880.0, 40)
    fun playReceive(context: Context) = tone(660.0, 36)
    fun playReact(context: Context) = tone(990.0, 28)
    fun playAnswer(context: Context) = tone(740.0, 50)
    fun playHangup(context: Context) = tone(420.0, 60)

    private fun tone(freq: Double, ms: Int) {
        if (!ThemeStore.prefs.value.sounds) return
        try {
            val rate = 22050
            val count = (rate * ms / 1000).coerceAtLeast(1)
            val pcm = ShortArray(count)
            for (i in pcm.indices) {
                val env = 1.0 - (i.toDouble() / count)
                pcm[i] = (sin(2.0 * Math.PI * freq * i / rate) * env * 7000.0).toInt().toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching {
                    track.stop()
                    track.release()
                }
            }, (ms + 40).toLong())
        } catch (_: Exception) {
        }
    }

    @Suppress("unused")
    fun ensurePool(context: Context): SoundPool {
        pool.get()?.let { return it }
        val created = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        return if (pool.compareAndSet(null, created)) created else {
            created.release()
            pool.get()!!
        }
    }
}
