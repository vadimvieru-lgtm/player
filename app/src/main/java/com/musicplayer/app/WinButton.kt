package com.musicplayer.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Button
import kotlin.math.max

/** Buton în stil Windows 95: relief 3D, se "apasă" la atingere; `active` = tab selectat. */
class WinButton(ctx: Context, label: String) : Button(ctx) {
    var active = false
        set(v) { field = v; invalidate() }
    private val p = Paint()

    init {
        text = label
        background = null
        isAllCaps = false
        stateListAnimator = null
        typeface = Typeface.MONOSPACE
        textSize = 13f
        setTextColor(Color.BLACK)
        setPadding(0, 0, 0, 0)
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
    }

    private fun fill(c: Canvas, l: Float, t: Float, r: Float, b: Float, col: Int) {
        p.color = col; c.drawRect(l, t, r, b, p)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val s = max(1f, resources.displayMetrics.density)
        val down = isPressed || active
        val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt()
        val lgray = 0xFFDFDFDF.toInt(); val dgray = 0xFF808080.toInt()
        val ot = if (down) black else white
        val ob = if (down) white else black
        val it = if (down) dgray else lgray
        val ib = if (down) lgray else dgray
        fill(c, 0f, 0f, w, h, if (active) 0xFFA8A8A8.toInt() else 0xFFC0C0C0.toInt())
        fill(c, 0f, h - s, w, h, ob); fill(c, w - s, 0f, w, h, ob)
        fill(c, 0f, 0f, w, s, ot); fill(c, 0f, 0f, s, h, ot)
        fill(c, s, h - 2 * s, w - s, h - s, ib); fill(c, w - 2 * s, s, w - s, h - s, ib)
        fill(c, s, s, w - s, 2 * s, it); fill(c, s, s, 2 * s, h - s, it)
        c.save()
        if (down) c.translate(s, s)
        super.onDraw(c)
        c.restore()
    }
}
