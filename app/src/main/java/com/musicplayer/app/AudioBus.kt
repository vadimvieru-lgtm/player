package com.musicplayer.app

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** Date audio în timp real (din Visualizer), citite de EyeView. */
object AudioBus {
    @Volatile var lastNs = 0L
    @Volatile var bass = 0f
    @Volatile var mid = 0f
    @Volatile var high = 0f
    @Volatile var beatSeq = 0
    val bands = FloatArray(24)

    private var peak = 40f
    private var avg = 0f
    private var lastBeatNs = 0L

    fun feed(fft: ByteArray, rateMilli: Int) {
        val n = fft.size / 2
        if (n < 8) return
        val binHz = (rateMilli / 1000f) / fft.size
        val mags = FloatArray(n)
        var mx = 0f
        for (k in 1 until n) {
            val re = fft[2 * k].toFloat(); val im = fft[2 * k + 1].toFloat()
            val m = sqrt(re * re + im * im)
            mags[k] = m; if (m > mx) mx = m
        }
        peak = max(max(peak * 0.995f, mx), 30f)

        fun avgRange(a: Int, b: Int): Float {
            val lo = a.coerceIn(1, n - 1); val hi = max(lo + 1, b).coerceAtMost(n)
            var s = 0f
            for (k in lo until hi) s += mags[k]
            return (s / (hi - lo) / peak).coerceIn(0f, 1f)
        }
        val kHi = max(8f, (10000f / binHz).coerceAtMost((n - 1).toFloat()))
        for (i in 0 until 24) {
            val a = kotlin.math.floor(kHi.pow(i / 24f)).toInt()
            val b = kotlin.math.floor(kHi.pow((i + 1) / 24f)).toInt()
            bands[i] = avgRange(a, b)
        }
        val kBass = max(2, (150f / binHz).toInt())
        val kMid = max(kBass + 1, (2000f / binHz).toInt())
        val e = avgRange(1, kBass) * 1.6f
        bass = e.coerceIn(0f, 1f)
        mid = avgRange(kBass, kMid) * 1.6f
        high = avgRange(kMid, kHi.toInt()) * 2f

        avg = avg * 0.93f + e * 0.07f
        val now = System.nanoTime()
        if (e > avg * 1.3f + 0.08f && now - lastBeatNs > 280_000_000L) {
            lastBeatNs = now
            beatSeq++
        }
        lastNs = now
    }
}
