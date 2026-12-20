package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-asset procedural sound synthesizer using pre-computed PCM buffers.
 * Plays crisp low-latency FPS audio effects without requiring audio files.
 */
class SoundEngine {
    private val sampleRate = 22050
    private val executor: ExecutorService = Executors.newFixedThreadPool(3)

    @Volatile
    var enabled: Boolean = true

    private val rifleBuf: ShortArray by lazy { synthRifle() }
    private val shotgunBuf: ShortArray by lazy { synthShotgun() }
    private val reloadBuf: ShortArray by lazy { synthReload() }
    private val hitBuf: ShortArray by lazy { synthHit(false) }
    private val critBuf: ShortArray by lazy { synthHit(true) }
    private val enemyShotBuf: ShortArray by lazy { synthEnemyShot() }
    private val playerHurtBuf: ShortArray by lazy { synthHurt() }
    private val pickupBuf: ShortArray by lazy { synthPickup() }
    private val jumpBuf: ShortArray by lazy { synthJump() }
    private val dashBuf: ShortArray by lazy { synthDash() }
    private val explosionBuf: ShortArray by lazy { synthExplosion() }
    private val bossRoarBuf: ShortArray by lazy { synthBossRoar() }
    private val waveHornBuf: ShortArray by lazy { synthWaveHorn() }
    private val victoryBuf: ShortArray by lazy { synthVictory() }

    fun playRifle() = play(rifleBuf, 0.55f)
    fun playShotgun() = play(shotgunBuf, 0.72f)
    fun playReload() = play(reloadBuf, 0.50f)
    fun playHit(crit: Boolean) = play(if (crit) critBuf else hitBuf, if (crit) 0.58f else 0.42f)
    fun playEnemyShot() = play(enemyShotBuf, 0.28f)
    fun playHurt() = play(playerHurtBuf, 0.60f)
    fun playPickup() = play(pickupBuf, 0.55f)
    fun playJump() = play(jumpBuf, 0.35f)
    fun playDash() = play(dashBuf, 0.42f)
    fun playExplosion() = play(explosionBuf, 0.80f)
    fun playBossRoar() = play(bossRoarBuf, 0.82f)
    fun playWaveHorn() = play(waveHornBuf, 0.52f)
    fun playVictory() = play(victoryBuf, 0.65f)

    private fun play(buffer: ShortArray, volume: Float) {
        if (!enabled) return
        executor.execute {
            try {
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
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buffer.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.setVolume(volume)
                track.write(buffer, 0, buffer.size)
                track.play()
                val durationMs = (buffer.size * 1000L) / sampleRate + 60L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Ignore audio errors on headless/restricted environments
            }
        }
    }

    fun release() {
        executor.shutdownNow()
    }

    private fun synthRifle(): ShortArray {
        val len = (sampleRate * 0.14f).toInt()
        val rng = Random(11)
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 28f)
            val snap = sin(2.0 * PI * (240.0 * exp(-t * 16f) + 65.0) * t).toFloat()
            val noise = (rng.nextFloat() * 2f - 1f) * exp(-t * 36f)
            ((snap * 0.55f + noise * 0.65f) * env * 28000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthShotgun(): ShortArray {
        val len = (sampleRate * 0.30f).toInt()
        val rng = Random(23)
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 13f)
            val boom = sin(2.0 * PI * (120.0 * exp(-t * 9f) + 38.0) * t).toFloat()
            val noise = (rng.nextFloat() * 2f - 1f) * exp(-t * 17f)
            ((boom * 0.72f + noise * 0.75f) * env * 30000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthReload(): ShortArray {
        val len = (sampleRate * 0.24f).toInt()
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val c1 = if (t < 0.05f) exp(-t * 90f) * sin(2.0 * PI * 900.0 * t).toFloat() else 0f
            val c2 = if (t > 0.12f) exp(-(t - 0.12f) * 80f) * sin(2.0 * PI * 1400.0 * (t - 0.12f)).toFloat() else 0f
            ((c1 + c2) * 20000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthHit(crit: Boolean): ShortArray {
        val len = (sampleRate * (if (crit) 0.12f else 0.07f)).toInt()
        val f1 = if (crit) 1680.0 else 980.0
        val f2 = if (crit) 2480.0 else 1320.0
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * (if (crit) 26f else 42f))
            val sig = sin(2.0 * PI * f1 * t).toFloat() * 0.6f + sin(2.0 * PI * f2 * t).toFloat() * 0.4f
            (sig * env * 22000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthEnemyShot(): ShortArray {
        val len = (sampleRate * 0.16f).toInt()
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 20f)
            val f = 520.0 * exp(-t * 8f) + 140.0
            (sin(2.0 * PI * f * t).toFloat() * env * 19000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthHurt(): ShortArray {
        val len = (sampleRate * 0.22f).toInt()
        val rng = Random(41)
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 15f)
            val thud = sin(2.0 * PI * 95.0 * t).toFloat() * 0.8f
            val crunch = (rng.nextFloat() * 2f - 1f) * 0.35f
            ((thud + crunch) * env * 26000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthPickup(): ShortArray {
        val len = (sampleRate * 0.26f).toInt()
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val f = when {
                t < 0.08f -> 587.33
                t < 0.16f -> 783.99
                else -> 1046.5
            }
            val env = exp(-(t % 0.085f) * 18f) * (1f - t / 0.28f).coerceAtLeast(0f)
            (sin(2.0 * PI * f * t).toFloat() * env * 21000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthJump(): ShortArray {
        val len = (sampleRate * 0.14f).toInt()
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 18f)
            val f = 180.0 + t * 900.0
            (sin(2.0 * PI * f * t).toFloat() * env * 16000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthDash(): ShortArray {
        val len = (sampleRate * 0.18f).toInt()
        val rng = Random(7)
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = sin(PI * (t / 0.18f)).toFloat()
            val whoosh = (rng.nextFloat() * 2f - 1f) * 0.55f + sin(2.0 * PI * (340.0 - t * 900.0) * t).toFloat() * 0.35f
            (whoosh * env * 17000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthExplosion(): ShortArray {
        val len = (sampleRate * 0.58f).toInt()
        val rng = Random(99)
        var lp = 0f
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 5.6f)
            val n = rng.nextFloat() * 2f - 1f
            lp = lp * 0.86f + n * 0.14f
            val sub = sin(2.0 * PI * (72.0 * exp(-t * 4f) + 28.0) * t).toFloat()
            ((lp * 1.15f + sub * 0.65f) * env * 30000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthBossRoar(): ShortArray {
        val len = (sampleRate * 0.92f).toInt()
        val rng = Random(53)
        var lp = 0f
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = (t / 0.12f).coerceAtMost(1f) * exp(-(t - 0.12f).coerceAtLeast(0f) * 3.1f)
            val f = 108.0 - t * 44.0 + sin(2.0 * PI * 19.0 * t) * 14.0
            val growl = sin(2.0 * PI * f * t).toFloat() * 0.55f + sin(2.0 * PI * f * 1.5 * t).toFloat() * 0.3f
            val n = rng.nextFloat() * 2f - 1f
            lp = lp * 0.9f + n * 0.1f
            ((growl + lp * 0.45f) * env * 29000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthWaveHorn(): ShortArray {
        val len = (sampleRate * 0.55f).toInt()
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val env = (t / 0.08f).coerceAtMost(1f) * exp(-(t - 0.08f).coerceAtLeast(0f) * 3.4f)
            val f = if (t < 0.25f) 220.0 else 277.18
            val sig = sin(2.0 * PI * f * t).toFloat() * 0.6f + sin(2.0 * PI * f * 2.0 * t).toFloat() * 0.25f
            (sig * env * 19000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthVictory(): ShortArray {
        val len = (sampleRate * 0.85f).toInt()
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)
        return ShortArray(len) { i ->
            val t = i.toFloat() / sampleRate
            val idx = ((t / 0.16f).toInt()).coerceIn(0, 3)
            val localT = (t - idx * 0.16f).coerceAtLeast(0f)
            val env = exp(-localT * 4.2f) * (1f - t / 0.95f).coerceAtLeast(0f)
            val f = notes[idx]
            val sig = sin(2.0 * PI * f * t).toFloat() * 0.6f + sin(2.0 * PI * f * 1.5 * t).toFloat() * 0.2f
            (sig * env * 22000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
