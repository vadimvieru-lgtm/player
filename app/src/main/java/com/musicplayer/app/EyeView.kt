package com.musicplayer.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/**
 * Ochiul ASCII care se transformă în alte scene (spectru, vortex, plasmă, glob)
 * și reacționează la tempo: pupila bate, ochiul clipește și se uită în ritmul muzicii.
 */
class EyeView(ctx: Context) : View(ctx) {

    var playing = false
        set(v) {
            if (field != v) {
                field = v
                beatCount = 0
                setScene(if (v) SEQ[seqIdx % SEQ.size] else 0)
            }
        }

    companion object {
        const val STYLES = 6
        const val SCENES = 5
        private val NAMES = arrayOf("CRIMSON", "CYBER", "HYPNO", "SLEEPY", "RAGE", "MATRIX")
        private val SCENE_NAMES = arrayOf("EYE", "SPECTRUM", "VORTEX", "PLASMA", "ORB")
        private val SEQ = intArrayOf(0, 1, 0, 2, 0, 3, 0, 4)
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    private val ramp = " .'`^\",:;Il!i><~+_-?][}{1)(|\\/tfjrxnuvczXYUJCLQ0OZmwqpdbkhao*#MW&8%B@\$".map { it.toString() }
    private val rnd = Random(System.nanoTime())
    private val cols0 = 90

    // timp / ochi
    private var t = 0f
    private var last = 0L
    private var blinkT = 0f
    private var nextBlink = 2f
    private var gx = 0f; private var gy = 0f
    private var tx = 0f; private var ty = 0f
    private var nextLook = 1.5f

    // stil (paletă + comportament ochi)
    private var style = 0
    private var lookMin = 1.2f; private var lookMax = 4.2f; private var centerBias = 4
    private var blinkMin = 2.5f; private var blinkMax = 6f; private var blinkRate = 4.5f
    private var lidMax = 0.68f; private var spin = 1f; private var spiral = 0f
    private var beatAmp = 0.04f; private var beatSpeed = 4f; private var jitter = 0f
    private var pr = 255f; private var pg = 60f; private var pb = 57f
    private var labelT = 0f

    // scene + tranziție
    private var scene = 0
    private var prevScene = 0
    private var trans = 1f
    private var seqIdx = 0

    // audio / tempo
    private var beat = 0f
    private var waveT = 2f
    private var beatCount = 0
    private var seenBeat = 0
    private var fakePhase = 0f
    private var bassS = 0f; private var midS = 0f; private var highS = 0f
    private val bandsL = FloatArray(24)
    private val peaks = FloatArray(24)

    // cadru curent
    private var fCols = 0; private var fRows = 0
    private var fLid = 0.6f; private var fGazeX = 0f; private var fGazeY = 0f
    private var fPupilR = 0.21f; private var fIrisR = 0.56f
    private var oc: String? = null
    private var ocol = 0

    init { setStyle(0); labelT = 0f }

    fun setStyle(i: Int) {
        style = ((i % STYLES) + STYLES) % STYLES
        when (style) {
            0 -> { lookMin = 1.2f; lookMax = 4.2f; centerBias = 4; blinkMin = 2.5f; blinkMax = 6f; blinkRate = 4.5f
                   lidMax = 0.68f; spin = 1f; spiral = 0f; beatAmp = 0.04f; beatSpeed = 4f; jitter = 0f
                   pr = 255f; pg = 60f; pb = 57f }
            1 -> { lookMin = 0.4f; lookMax = 1.4f; centerBias = 6; blinkMin = 3f; blinkMax = 7f; blinkRate = 7f
                   lidMax = 0.64f; spin = 2.4f; spiral = 0f; beatAmp = 0.03f; beatSpeed = 9f; jitter = 0f
                   pr = 40f; pg = 220f; pb = 255f }
            2 -> { lookMin = 3f; lookMax = 6f; centerBias = 2; blinkMin = 4f; blinkMax = 8f; blinkRate = 3.5f
                   lidMax = 0.7f; spin = 1.6f; spiral = 1f; beatAmp = 0.08f; beatSpeed = 2f; jitter = 0f
                   pr = 190f; pg = 80f; pb = 255f }
            3 -> { lookMin = 3f; lookMax = 7f; centerBias = 3; blinkMin = 1.5f; blinkMax = 3.5f; blinkRate = 2f
                   lidMax = 0.38f; spin = 0.4f; spiral = 0f; beatAmp = 0.02f; beatSpeed = 1.5f; jitter = 0f
                   pr = 150f; pg = 200f; pb = 255f }
            4 -> { lookMin = 0.2f; lookMax = 0.8f; centerBias = 8; blinkMin = 4f; blinkMax = 8f; blinkRate = 9f
                   lidMax = 0.56f; spin = 3.2f; spiral = 0f; beatAmp = 0.07f; beatSpeed = 14f; jitter = 0.05f
                   pr = 255f; pg = 120f; pb = 20f }
            else -> { lookMin = 0.8f; lookMax = 2.5f; centerBias = 5; blinkMin = 2f; blinkMax = 5f; blinkRate = 5f
                   lidMax = 0.7f; spin = 1.5f; spiral = 0.4f; beatAmp = 0.05f; beatSpeed = 6f; jitter = 0f
                   pr = 60f; pg = 255f; pb = 110f }
        }
        labelT = 2.5f
    }
    fun nextStyle() = setStyle(style + 1)

    private fun setScene(s: Int) {
        val n = ((s % SCENES) + SCENES) % SCENES
        if (n != scene) { prevScene = scene; scene = n; trans = 0f; labelT = 2.5f }
    }
    fun nextScene() = setScene(scene + 1)

    /** Apelat la schimbarea piesei: alege paleta și secvența de scene după numele piesei. */
    fun setTrackKey(h: Int) {
        val k = h and 0x7fffffff
        setStyle((k / 8) % STYLES)
        seqIdx = k % SEQ.size
        beatCount = 0
        if (playing) setScene(SEQ[seqIdx])
    }

    private fun advanceScene() { seqIdx++; setScene(SEQ[seqIdx % SEQ.size]) }

    private fun onBeat() {
        beat = 1f; waveT = 0f; beatCount++
        if (beatCount % 16 == 0) advanceScene()
        if (beatCount % 4 == 0) nextLook = min(nextLook, 0.05f)       // privire nouă la 4 bătăi
        if (beatCount % 8 == 0 && blinkT <= 0f) blinkT = 1f            // clipit la 8 bătăi
    }

    // ---------- utilitare ----------
    private fun ch(v: Float) = ramp[(v.coerceIn(0f, 1f) * (ramp.size - 1)).toInt()]
    private fun sstep(a: Float, b: Float, x: Float): Float {
        val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3f - 2f * k)
    }
    private fun rgb(r: Float, g: Float, b: Float) =
        Color.rgb(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
    private fun pal(i: Float): Int {
        val kc = 0.22f + 0.78f * i; val gl = i * i * i * 70f
        return rgb(pr * kc + gl, pg * kc + gl, pb * kc + gl)
    }
    private fun put(c: String, col: Int) { oc = c; ocol = col }
    private fun hash(x: Int, y: Int) = (((x * 73856093) xor (y * 19349663)) and 255) / 255f

    // ---------- audio ----------
    private fun syncAudio(dt: Float) {
        beat = max(0f, beat - dt * 3.5f)
        if (waveT < 2f) waveT += dt * 1.3f
        if (!playing) {
            bassS *= 0.9f; midS *= 0.9f; highS *= 0.9f
            for (i in 0 until 24) bandsL[i] = max(0f, bandsL[i] - dt * 2.5f)
        } else {
            val live = AudioBus.lastNs != 0L && System.nanoTime() - AudioBus.lastNs < 500_000_000L
            if (live) {
                if (AudioBus.beatSeq != seenBeat) { seenBeat = AudioBus.beatSeq; onBeat() }
                bassS = AudioBus.bass; midS = AudioBus.mid.coerceIn(0f, 1f); highS = AudioBus.high.coerceIn(0f, 1f)
                for (i in 0 until 24) bandsL[i] = max(AudioBus.bands[i], bandsL[i] - dt * 2.5f)
            } else {          // fără acces la sunet: ritm simulat ~120 BPM
                fakePhase += dt * 2f
                if (fakePhase >= 1f) { fakePhase -= 1f; onBeat() }
                bassS = beat; midS = 0.5f + 0.3f * sin(t * 3f); highS = 0.4f + 0.3f * sin(t * 7f)
                for (i in 0 until 24) {
                    val v = (0.5f + 0.5f * sin(t * (2f + i * 0.37f) + i)) * (0.3f + 0.7f * beat) * (1f - i / 40f)
                    bandsL[i] = max(v, bandsL[i] - dt * 2.5f)
                }
            }
        }
        for (i in 0 until 24) peaks[i] = max(bandsL[i], peaks[i] - dt * 0.5f)
    }

    private fun update(dt: Float) {
        nextBlink -= dt
        if (nextBlink <= 0f && blinkT <= 0f) { blinkT = 1f; nextBlink = blinkMin + rnd.nextFloat() * (blinkMax - blinkMin) }
        if (blinkT > 0f) blinkT = max(0f, blinkT - dt * blinkRate)
        nextLook -= dt
        if (nextLook <= 0f) {
            if (rnd.nextInt(centerBias) == 0) { tx = 0f; ty = 0f }
            else { tx = rnd.nextFloat() * 2f - 1f; ty = rnd.nextFloat() * 2f - 1f }
            nextLook = lookMin + rnd.nextFloat() * (lookMax - lookMin)
        }
        val k = min(1f, dt * 6f)
        gx += (tx - gx) * k
        gy += (ty - gy) * k
        if (trans < 1f) trans = min(1f, trans + dt * 0.9f)
    }

    // ---------- scene ----------
    private fun eyeCell(x: Int, y: Int, xv: Float, yv: Float) {
        val lim = fLid * cos((xv * 0.85f).coerceIn(-1.5f, 1.5f))
        val e = abs(yv) / max(lim, 0.001f)
        if (e >= 1f) {
            if (sin(x * 0.7f + y * 1.3f + t * 0.5f) > 0.85f) put(".", rgb(pr * 0.25f, pg * 0.25f, pb * 0.25f))
            return
        }
        if (e > 0.8f) {
            val k = sstep(0.8f, 1f, e); val kk = 0.75f - 0.45f * k
            put(ch(0.6f + 0.4f * k), rgb(pr * kk, pg * kk, pb * kk))
            return
        }
        val dx = xv - fGazeX; val dy = yv - fGazeY
        val d = sqrt(dx * dx + dy * dy)
        val a = atan2(dy, dx)
        if (d < fPupilR) {
            val hx = abs(dx + 0.08f); val hy = abs(dy + 0.07f)
            if (hx < 0.045f && hy < 0.06f) put("@", Color.WHITE)
            else if (hx < 0.09f && hy < 0.10f) put("*", 0xFFFFB4B4.toInt())
            else if (d > fPupilR * 0.72f) put(ch(0.55f), rgb(pr * 0.16f, pg * 0.16f, pb * 0.16f))
        } else if (d < fIrisR) {
            val r = ((d - fPupilR) / (fIrisR - fPupilR)).coerceIn(0f, 1f)
            val f1 = 0.5f + 0.5f * sin(a * 26f + d * (14f + spiral * 50f) - t * spin * (1f + spiral))
            val f2 = 0.5f + 0.5f * sin(a * 11f - d * 20f + t * 0.7f * spin)
            var inten = 0.30f + 0.45f * f1 + 0.2f * f2
            inten += 0.25f * (1f - sstep(0f, 0.25f, r)) + 0.25f * beat * (1f - r)
            inten *= 1f - 0.55f * sstep(0.78f, 1f, r)
            inten = inten.coerceIn(0f, 1f)
            put(ch(0.25f + 0.75f * inten), pal(inten))
        } else {
            val shade = max(0f, 1f - (d - fIrisR) * 0.7f)
            val inten = (shade * (1f - 0.6f * e * e) + 0.06f * sin(x * 2.1f + y * 1.7f)).coerceIn(0f, 1f)
            val vein = d > fIrisR + 0.12f && sin(xv * 19f + sin(yv * 7f + 1.3f) * 2.5f) > 0.9f
            if (vein) put("~", rgb(pr * 0.72f, pg * 0.72f, pb * 0.72f))
            else { val v = 70f + 185f * inten; put(ch(0.15f + 0.8f * inten), rgb(v, v, v)) }
        }
    }

    private fun barsCell(x: Int, y: Int) {
        val nb = max(1, fCols / 3)
        val bi = ((x / 3) * 24 / nb).coerceIn(0, 23)
        val lvl = sqrt(bandsL[bi]).coerceIn(0f, 1f)
        val top = fRows * (1f - lvl)
        val rowF = y.toFloat()
        if (x % 3 == 2) return
        val pk = fRows * (1f - sqrt(peaks[bi]).coerceIn(0f, 1f))
        if (peaks[bi] > 0.05f && abs(rowF - pk) < 0.6f) { put("=", Color.WHITE); return }
        if (rowF >= top && lvl > 0.02f) {
            val rel = (fRows - rowF) / fRows
            val kc = 0.35f + 0.65f * rel
            if (rowF - top < 1f) put("@", pal(1f)) else put(ch(0.3f + 0.6f * rel), pal(kc))
        } else if (y == fRows - 1) put("_", pal(0.25f))
    }

    private fun vortexCell(xv: Float, yv: Float) {
        val r = sqrt(xv * xv + yv * yv); val a = atan2(yv, xv)
        val rr = r * (1f - 0.10f * beat)
        val k1 = 0.5f + 0.5f * sin(a * 5f + 3.5f / (rr + 0.12f) - t * (2f + 3f * bassS))
        val k2 = 0.5f + 0.5f * sin(rr * 16f - t * 5f)
        var inten = (k1 * 0.6f + k2 * 0.4f) * sstep(0.04f, 0.4f, rr) * (1f - sstep(1.1f, 1.6f, r))
        inten += 0.2f * beat * (1f - sstep(0f, 0.8f, rr))
        inten = inten.coerceIn(0f, 1f)
        if (inten < 0.1f) return
        put(ch(inten), pal(inten))
    }

    private fun plasmaCell(xv: Float, yv: Float) {
        val r = sqrt(xv * xv + yv * yv)
        val v = sin(xv * 4f + t) + sin(yv * 5f - t * 1.3f) + sin((xv + yv) * 3f + t * 0.7f + bassS * 3f) + sin(r * 6f - t * 2f - beat * 2f)
        var inten = (v + 4f) / 8f
        inten = (inten * inten * 1.4f * (0.65f + 0.35f * beat + 0.2f * midS)).coerceIn(0f, 1f)
        if (inten < 0.12f) return
        val m = 0.5f + 0.5f * sin(v * 2f + t)
        val kc = 0.25f + 0.75f * inten
        put(ch(inten), rgb((pr * (1f - m) + pb * m) * kc, (pg * (1f - m) + pr * m) * kc, (pb * (1f - m) + pg * m) * kc))
    }

    private fun orbCell(xv: Float, yv: Float) {
        val rad0 = 0.60f + 0.12f * beat + 0.04f * bassS
        val r2 = xv * xv + yv * yv
        if (r2 < rad0 * rad0) {
            val z = sqrt(rad0 * rad0 - r2)
            val nx = xv / rad0; val ny = yv / rad0; val nz = z / rad0
            val lon = atan2(nx, nz) + t * (0.8f + bassS)
            val lat = asin(ny.coerceIn(-1f, 1f))
            val tex = 0.5f + 0.5f * sin(lon * 8f + lat * 3f)
            val f = lon / 6.2832f
            val bi = ((f - floor(f)) * 24f).toInt().coerceIn(0, 23)
            val light = max(0f, -0.4f * nx - 0.5f * ny + 0.75f * nz)
            val inten = ((0.2f + 0.8f * light) * (0.35f + 0.45f * tex + 0.3f * bandsL[bi])).coerceIn(0f, 1f)
            put(ch(0.08f + 0.92f * inten), pal(inten))
        } else if (waveT < 1f) {
            val rad = sqrt(r2)
            val wave = rad0 + 0.06f + 0.7f * waveT
            if (abs(rad - wave) < 0.03f) put(if (waveT < 0.5f) "o" else ".", pal(1f - waveT))
        }
    }

    // ---------- desen ----------
    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.033f else min(0.1f, (now - last) / 1e9f)
        last = now
        t += dt
        syncAudio(dt)
        update(dt)

        canvas.drawColor(0xFF050507.toInt())
        val w = width.toFloat(); val h = height.toFloat()
        paint.textSize = (w / cols0) / 0.6f
        val cw = paint.measureText("M")
        val chh = paint.fontSpacing
        val cols = max(10, (w / cw).toInt())
        val rows = max(6, (h / chh).toInt())
        val ox = (w - cols * cw) / 2f
        val oy = (h - rows * chh) / 2f
        val u = 2.9f / cols
        val aspect = chh / cw
        fCols = cols; fRows = rows

        fLid = max(0.04f, lidMax * (1f - sin(blinkT * PI.toFloat())))
        fGazeX = gx * 0.38f + (rnd.nextFloat() - 0.5f) * jitter
        fGazeY = gy * 0.22f + (rnd.nextFloat() - 0.5f) * jitter
        val bp = if (playing) beatAmp * 0.6f * sin(t * beatSpeed) + 0.08f * beat else 0f
        fPupilR = 0.21f + bp
        fIrisR = 0.56f + bp * 0.5f

        val edge = trans * 1.3f
        for (y in 0 until rows) {
            val yv = (y - rows / 2f + 0.5f) * u * aspect
            val by = oy + (y + 1) * chh - paint.descent()
            for (x in 0 until cols) {
                val xv = (x - cols / 2f + 0.5f) * u
                oc = null
                var sc = scene
                var wv = 0f
                if (trans < 1f) {
                    wv = sqrt(xv * xv + yv * yv) / 1.6f * 0.75f + hash(x, y) * 0.25f
                    if (wv >= edge) sc = prevScene
                }
                when (sc) {
                    0 -> eyeCell(x, y, xv, yv)
                    1 -> barsCell(x, y)
                    2 -> vortexCell(xv, yv)
                    3 -> plasmaCell(xv, yv)
                    else -> orbCell(xv, yv)
                }
                if (trans < 1f && abs(wv - edge) < 0.035f) put("@", rgb(pr, pg, pb))
                val s = oc
                if (s != null) {
                    paint.color = ocol
                    canvas.drawText(s, ox + x * cw, by, paint)
                }
            }
        }
        if (labelT > 0f) {
            labelT -= dt
            paint.textSize = (w / cols0) / 0.6f * 1.8f
            paint.color = rgb(pr, pg, pb)
            canvas.drawText("[" + SCENE_NAMES[scene] + " / " + NAMES[style] + "]", w * 0.03f, h - h * 0.04f, paint)
        }
        postInvalidateDelayed(33)
    }
}
