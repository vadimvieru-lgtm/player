package com.musicplayer.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/** Ochiul Crimson ASCII: clipește la intervale aleatorii și se uită în direcții aleatorii. */
class EyeView(ctx: Context) : View(ctx) {
    var playing = false

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    private val ramp = " .:-=+*#%@".map { it.toString() }
    private val rnd = Random(System.nanoTime())
    private val cols0 = 46

    private var t = 0f
    private var last = 0L
    private var blinkT = 0f
    private var nextBlink = 2f
    private var gx = 0f; private var gy = 0f
    private var tx = 0f; private var ty = 0f
    private var nextLook = 1.5f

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
        val dt = if (last == 0L) 0.016f else min(0.1f, (now - last) / 1e9f)
        last = now
        t += dt
        update(dt)

        canvas.drawColor(0xFF050507.toInt())
        val w = width.toFloat(); val h = height.toFloat()
        paint.textSize = (w / cols0) / 0.6f
        val cw = paint.measureText("M")
        val ch = paint.fontSpacing
        val cols = max(10, (w / cw).toInt())
        val rows = max(6, (h / ch).toInt())
        val ox = (w - cols * cw) / 2f
        val oy = (h - rows * ch) / 2f
        val u = 2.9f / cols
        val aspect = ch / cw

        val blink = sin(blinkT * PI.toFloat())
        val lidOpen = max(0.04f, 0.68f * (1f - blink))
        val gazeX = gx * 0.38f
        val gazeY = gy * 0.22f
        val beat = if (playing) 0.04f * sin(t * 4f) else 0f
        val pupilR = 0.21f + beat
        val irisR = 0.56f + beat * 0.5f

        for (y in 0 until rows) {
            val yv = (y - rows / 2f + 0.5f) * u * aspect
            val by = oy + (y + 1) * ch - paint.descent()
            for (x in 0 until cols) {
                val xv = (x - cols / 2f + 0.5f) * u
                val bx = ox + x * cw
                val inEye = abs(yv) < lidOpen * cos((xv * 0.85f).coerceIn(-1.5f, 1.5f))
                if (!inEye) {
                    if (sin(x * 0.7f + y * 1.3f + t * 0.5f) > 0.82f) {
                        paint.color = 0xFF3F0D12.toInt()
                        canvas.drawText(".", bx, by, paint)
                    }
                    continue
                }
                val dx = xv - gazeX
                val dy = yv - gazeY
                val d = sqrt(dx * dx + dy * dy)
                val a = atan2(dy, dx)
                if (d < pupilR) {
                    if (abs(dx + 0.08f) < 0.07f && abs(dy + 0.07f) < 0.07f) {
                        paint.color = Color.WHITE
                        canvas.drawText("@", bx, by, paint)
                    }
                } else if (d < irisR) {
                    val streak = 0.5f + 0.5f * sin(a * 18f + d * 12f - t * 1.2f)
                    val idx = (streak * (ramp.size - 1)).toInt().coerceIn(1, ramp.size - 1)
                    paint.color = if (streak > 0.55f) 0xFFDC2626.toInt() else 0xFF7F1D1D.toInt()
                    canvas.drawText(ramp[idx], bx, by, paint)
                } else {
                    val shade = max(0f, 1f - (d - irisR) * 0.75f)
                    val idx = (shade * (ramp.size - 1)).toInt().coerceIn(1, ramp.size - 1)
                    val v = (140 + 110 * shade).toInt().coerceIn(0, 255)
                    paint.color = Color.rgb(v, v, v)
                    canvas.drawText(ramp[idx], bx, by, paint)
                }
            }
        }
        postInvalidateOnAnimation()
    }
}
