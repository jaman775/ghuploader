package com.example.ghuploader

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** ছোট লাইন-আইকন, কোডে আঁকা (কোনো ছবি ফাইল লাগে না)। গ্রিড ২৪×২৪। */
class IconView(ctx: Context, type: IconView.Type, tint: Int, sizeDp: Int) : View(ctx) {

    enum class Type {
        PLUS, REFRESH, UPLOAD, FOLDER, ZIP, TRASH, REPO, LOCK,
        CHEVRON_RIGHT, CHEVRON_LEFT, CHECK, CLOSE, BRANCH, ALERT, INFO,
        SEARCH, COMMIT, SIGN_OUT, CHECK_CIRCLE, CODE
    }

    var type: Type = type
        set(v) { field = v; invalidate() }
    var tint: Int = tint
        set(v) { field = v; invalidate() }

    private val px = (sizeDp * ctx.resources.displayMetrics.density).toInt()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(px + paddingLeft + paddingRight, px + paddingTop + paddingBottom)
    }

    private fun poly(c: Canvas, vararg pts: Float, close: Boolean = false) {
        val path = Path()
        path.moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) { path.lineTo(pts[i], pts[i + 1]); i += 2 }
        if (close) path.close()
        c.drawPath(path, p)
    }

    override fun onDraw(c: Canvas) {
        p.color = tint
        c.save()
        c.translate(paddingLeft.toFloat(), paddingTop.toFloat())
        val s = px / 24f
        c.scale(s, s)
        when (type) {
            Type.PLUS -> { c.drawLine(12f, 5f, 12f, 19f, p); c.drawLine(5f, 12f, 19f, 12f, p) }
            Type.REFRESH -> {
                c.drawArc(RectF(5f, 5f, 19f, 19f), -45f, 270f, false, p)
                poly(c, 17f, 3.5f, 17f, 7f, 13.5f, 7f)
            }
            Type.UPLOAD -> {
                c.drawLine(12f, 16f, 12f, 5f, p)
                poly(c, 7f, 10f, 12f, 5f, 17f, 10f)
                c.drawLine(5f, 19.5f, 19f, 19.5f, p)
            }
            Type.FOLDER -> poly(c, 3f, 6.5f, 9f, 6.5f, 11f, 8.5f, 21f, 8.5f, 21f, 19f, 3f, 19f, close = true)
            Type.ZIP -> {
                poly(c, 6f, 3f, 14f, 3f, 18f, 7f, 18f, 21f, 6f, 21f, close = true)
                poly(c, 14f, 3f, 14f, 7f, 18f, 7f)
                c.drawLine(10.5f, 12f, 13.5f, 12f, p)
                c.drawLine(10.5f, 15.5f, 13.5f, 15.5f, p)
            }
            Type.TRASH -> {
                c.drawLine(4f, 7f, 20f, 7f, p)
                poly(c, 9f, 7f, 9f, 4f, 15f, 4f, 15f, 7f)
                poly(c, 6f, 7f, 7f, 20f, 17f, 20f, 18f, 7f)
                c.drawLine(10f, 11f, 10f, 16f, p); c.drawLine(14f, 11f, 14f, 16f, p)
            }
            Type.REPO -> {
                c.drawRoundRect(RectF(5f, 3f, 19f, 21f), 2f, 2f, p)
                c.drawLine(5f, 17f, 19f, 17f, p)
                c.drawLine(9f, 7f, 15f, 7f, p)
            }
            Type.LOCK -> {
                c.drawRoundRect(RectF(6f, 11f, 18f, 21f), 2f, 2f, p)
                c.drawArc(RectF(8f, 4f, 16f, 12f), 180f, 180f, false, p)
                c.drawLine(8f, 8f, 8f, 11f, p); c.drawLine(16f, 8f, 16f, 11f, p)
            }
            Type.CHEVRON_RIGHT -> poly(c, 9f, 5f, 16f, 12f, 9f, 19f)
            Type.CHEVRON_LEFT -> poly(c, 15f, 5f, 8f, 12f, 15f, 19f)
            Type.CHECK -> poly(c, 5f, 12.5f, 10f, 17.5f, 19f, 7.5f)
            Type.CLOSE -> { c.drawLine(6f, 6f, 18f, 18f, p); c.drawLine(18f, 6f, 6f, 18f, p) }
            Type.BRANCH -> {
                c.drawCircle(6f, 5f, 2.2f, p); c.drawCircle(6f, 19f, 2.2f, p); c.drawCircle(18f, 8f, 2.2f, p)
                c.drawLine(6f, 7.2f, 6f, 16.8f, p)
                val path = Path()
                path.moveTo(18f, 10.2f); path.cubicTo(18f, 15f, 6f, 12f, 6f, 16.8f)
                c.drawPath(path, p)
            }
            Type.ALERT -> {
                poly(c, 12f, 3f, 22f, 20f, 2f, 20f, close = true)
                c.drawLine(12f, 9f, 12f, 14f, p); c.drawLine(12f, 17f, 12f, 17.1f, p)
            }
            Type.SEARCH -> {
                c.drawCircle(10.5f, 10.5f, 6f, p)
                c.drawLine(15f, 15f, 20f, 20f, p)
            }
            Type.COMMIT -> {
                c.drawCircle(12f, 12f, 3.6f, p)
                c.drawLine(3f, 12f, 8.4f, 12f, p); c.drawLine(15.6f, 12f, 21f, 12f, p)
            }
            Type.SIGN_OUT -> {
                poly(c, 10f, 4f, 4f, 4f, 4f, 20f, 10f, 20f)
                c.drawLine(9f, 12f, 20f, 12f, p)
                poly(c, 16f, 8f, 20f, 12f, 16f, 16f)
            }
            Type.CHECK_CIRCLE -> {
                c.drawCircle(12f, 12f, 9f, p)
                poly(c, 8f, 12.5f, 11f, 15.5f, 16f, 9.5f)
            }
            Type.CODE -> {
                poly(c, 8f, 7f, 3f, 12f, 8f, 17f)
                poly(c, 16f, 7f, 21f, 12f, 16f, 17f)
                c.drawLine(13.5f, 5f, 10.5f, 19f, p)
            }
            Type.INFO -> {
                c.drawCircle(12f, 12f, 9f, p)
                c.drawLine(12f, 11f, 12f, 16f, p); c.drawLine(12f, 8f, 12f, 8.1f, p)
            }
        }
        c.restore()
    }
}
