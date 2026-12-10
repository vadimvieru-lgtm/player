package com.musicplayer.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/** Ochiul Crimson ASCII detaliat: clipește și se uită aleatoriu. */
class EyeView(ctx: Context) : View(ctx) {
    var playing = false

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    private val ramp = " .'`^\",:;Il!i><~+_-?][}{1)(|\\/tfjrxnuvczXYUJCLQ0OZmwqpdbkhao*#MW&8%B@\$".map { it.toString() }
    private val rnd = Random(System.nanoTime())
    private val cols0 = 90

    private var t = 0f
    private var last = 0L
    private var blinkT = 0f
    private var nextBlink = 2f
    private var gx = 0f; private var gy = 0f
    private var tx = 0f; private var ty = 0f
    private var nextLook = 1.5f

    private fun ch(v: Float) = ramp[(v.coerceIn(0f, 1f) * (ramp.size - 1)).toInt()]
    private fun sstep(a: Float, b: Float, x: Float): Float {
        val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3f - 2f * k)
    }
    private fun rgb(r: Float, g: Float, b: Float) =
        Color.rgb(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))

    private fun update(dt: Float) {
        nextBlink -= dt
        if (nextBlink <= 0f && blinkT <= 0f) { blinkT = 1f; nextBlink = 2.5f + rnd.nextFloat() * 3.5f }
        if (blinkT > 0f) blinkT = max(0f, blinkT - dt * 4.5f)
        nextLook -= dt
        if (nextLook <= 0f) {
            if (rnd.nextInt(4) == 0) { tx = 0f; ty = 0f }
            else { tx = rnd.nextFloat() * 2f - 1f; ty = rnd.nextFloat() * 2f - 1f }
            nextLook = 1.2f + rnd.nextFloat() * 3f
        }
        val k = min(1f, dt * 6f)
        gx += (tx - gx) * k
        gy += (ty - gy) * k
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.033f else min(0.1f, (now - last) / 1e9f)
        last = now
        t += dt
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

        val blink = sin(blinkT * PI.toFloat())
        val lidOpen = max(0.04f, 0.68f * (1f - blink))
        val gazeX = gx * 0.38f
        val gazeY = gy * 0.22f
        val beat = if (playing) 0.04f * sin(t * 4f) else 0f
        val pupilR = 0.21f + beat
        val irisR = 0.56f + beat * 0.5f

        for (y in 0 until rows) {
            val yv = (y - rows / 2f + 0.5f) * u * aspect
            val by = oy + (y + 1) * chh - paint.descent()
            for (x in 0 until cols) {
                val xv = (x - cols / 2f + 0.5f) * u
                val bx = ox + x * cw
                val lim = lidOpen * cos((xv * 0.85f).coerceIn(-1.5f, 1.5f))
                val e = abs(yv) / max(lim, 0.001f)
                if (e >= 1f) {
                    if (sin(x * 0.7f + y * 1.3f + t * 0.5f) > 0.85f) {
                        paint.color = 0xFF3F0D12.toInt()
                        canvas.drawText(".", bx, by, paint)
                    }
                    continue
                }
                if (e > 0.8f) { // marginea pleoapei
                    val k = sstep(0.8f, 1f, e)
                    paint.color = rgb(190f - 110f * k, 30f - 10f * k, 36f - 14f * k)
                    canvas.drawText(ch(0.6f + 0.4f * k), bx, by, paint)
                    continue
                }
                val dx = xv - gazeX
                val dy = yv - gazeY
                val d = sqrt(dx * dx + dy * dy)
                val a = atan2(dy, dx)
                if (d < pupilR) {
                    val hx = abs(dx + 0.08f); val hy = abs(dy + 0.07f)
                    if (hx < 0.045f && hy < 0.06f) {
                        paint.color = Color.WHITE
                        canvas.drawText("@", bx, by, paint)
                    } else if (hx < 0.09f && hy < 0.10f) {
                        paint.color = 0xFFFFB4B4.toInt()
                        canvas.drawText("*", bx, by, paint)
                    } else if (d > pupilR * 0.72f) {
                        paint.color = 0xFF2A0508.toInt()
                        canvas.drawText(ch(0.55f), bx, by, paint)
                    }
                } else if (d < irisR) {
                    val r = ((d - pupilR) / (irisR - pupilR)).coerceIn(0f, 1f)
                    val f1 = 0.5f + 0.5f * sin(a * 26f + d * 14f - t * 1.0f)
                    val f2 = 0.5f + 0.5f * sin(a * 11f - d * 20f + t * 0.7f)
                    var inten = 0.30f + 0.45f * f1 + 0.2f * f2
                    inten += 0.25f * (1f - sstep(0f, 0.25f, r))
                    inten *= 1f - 0.55f * sstep(0.78f, 1f, r)
                    inten = inten.coerceIn(0f, 1f)
                    paint.color = rgb(60f + 195f * inten, 8f + 50f * inten * inten, 12f + 45f * inten * inten)
                    canvas.drawText(ch(0.25f + 0.75f * inten), bx, by, paint)
                } else {
                    val shade = max(0f, 1f - (d - irisR) * 0.7f)
                    var inten = shade * (1f - 0.6f * e * e) + 0.06f * sin(x * 2.1f + y * 1.7f)
                    inten = inten.coerceIn(0f, 1f)
                    val vein = d > irisR + 0.12f && sin(xv * 19f + sin(yv * 7f + 1.3f) * 2.5f) > 0.9f
                    if (vein) {
                        paint.color = 0xFFB91C1C.toInt()
                        canvas.drawText("~", bx, by, paint)
                    } else {
                        val v = 70f + 185f * inten
                        paint.color = rgb(v, v, v)
                        canvas.drawText(ch(0.15f + 0.8f * inten), bx, by, paint)
                    }
                }
            }
        }
        postInvalidateDelayed(33)
    }
}
