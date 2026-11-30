package id.beton.app.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import id.beton.core.ReportLine
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Menggambar grafik (diagram interaksi) ke Canvas Android; dipakai layar hasil dan PDF. */
object ChartDraw {
    private fun niceStep(range: Double): Double {
        val raw = range / 5
        val mag = 10.0.pow(floor(log10(raw)))
        val n = raw / mag
        return mag * when { n < 1.5 -> 1.0; n < 3.5 -> 2.0; n < 7.5 -> 5.0; else -> 10.0 }
    }

    fun draw(c: Canvas, ch: ReportLine.Chart, left: Float, top: Float, width: Float, height: Float, scale: Float = 1f) {
        val text = Paint().apply { textSize = 8f * scale; isAntiAlias = true; color = Color.DKGRAY }
        val axis = Paint().apply { color = Color.GRAY; strokeWidth = 0.8f * scale; style = Paint.Style.STROKE }
        val grid = Paint(axis).apply { color = Color.rgb(225, 225, 225); strokeWidth = 0.5f * scale }
        val colors = listOf(Color.rgb(120, 120, 120), Color.rgb(21, 101, 192))
        val padL = 42f * scale; val padB = 26f * scale; val padT = 16f * scale; val padR = 10f * scale
        val x0 = left + padL; val x1 = left + width - padR
        val y0 = top + height - padB; val y1 = top + padT

        val xs = ch.series.flatMap { s -> s.xy.map { it.first } } + ch.points.map { it.x } + 0.0
        val ys = ch.series.flatMap { s -> s.xy.map { it.second } } + ch.points.map { it.y } + 0.0
        val xStep = niceStep(max(1e-6, xs.max() - min(0.0, xs.min())))
        val yStep = niceStep(max(1e-6, ys.max() - ys.min()))
        val xMin = floor(min(0.0, xs.min()) / xStep) * xStep; val xMax = ceil(xs.max() * 1.05 / xStep) * xStep
        val yMin = floor(ys.min() / yStep) * yStep; val yMax = ceil(ys.max() * 1.05 / yStep) * yStep
        fun px(x: Double) = (x0 + (x - xMin) / (xMax - xMin) * (x1 - x0)).toFloat()
        fun py(y: Double) = (y0 - (y - yMin) / (yMax - yMin) * (y0 - y1)).toFloat()

        c.drawText(ch.title, left + padL, top + 10f * scale, Paint(text).apply { isFakeBoldText = true; color = Color.BLACK })
        var gx = xMin
        while (gx <= xMax + 1e-9) {
            c.drawLine(px(gx), y0, px(gx), y1, grid)
            c.drawText(fmtAxis(gx), px(gx) - 8f * scale, y0 + 10f * scale, text); gx += xStep
        }
        var gy = yMin
        while (gy <= yMax + 1e-9) {
            c.drawLine(x0, py(gy), x1, py(gy), grid)
            c.drawText(fmtAxis(gy), left + 2f * scale, py(gy) + 3f * scale, text); gy += yStep
        }
        c.drawRect(x0, y1, x1, y0, axis)
        c.drawLine(x0, py(0.0), x1, py(0.0), axis)
        c.drawText(ch.xLabel, (x0 + x1) / 2, y0 + 21f * scale, text)
        c.drawText(ch.yLabel, x0 + 3f * scale, y1 + 9f * scale, text)

        ch.series.forEachIndexed { k, s ->
            val p = Paint().apply {
                color = colors[k % colors.size]; strokeWidth = 1.4f * scale; style = Paint.Style.STROKE; isAntiAlias = true
                if (s.dashed) pathEffect = DashPathEffect(floatArrayOf(4f * scale, 3f * scale), 0f)
            }
            val path = Path()
            s.xy.forEachIndexed { j, (x, y) -> if (j == 0) path.moveTo(px(x), py(y)) else path.lineTo(px(x), py(y)) }
            c.drawPath(path, p)
            val ly = y1 + (12f + 10f * k) * scale
            c.drawLine(x1 - 110f * scale, ly - 3f * scale, x1 - 95f * scale, ly - 3f * scale, p)
            c.drawText(s.name, x1 - 92f * scale, ly, text)
        }
        for (pt in ch.points) {
            val p = Paint().apply { color = if (pt.ok) Color.rgb(46, 125, 50) else Color.rgb(198, 40, 40); isAntiAlias = true }
            c.drawCircle(px(pt.x), py(pt.y), 2.8f * scale, p)
            c.drawText(pt.name, px(pt.x) + 4f * scale, py(pt.y) - 3f * scale, Paint(text).apply { color = p.color })
        }
    }

    /** Menggambar [ReportLine.Drawing] berskala selebar [width] px; tinggi = width·h/w. */
    fun drawing(c: Canvas, d: ReportLine.Drawing, left: Float, top: Float, width: Float) {
        val k = width / d.width.toFloat()
        val u = d.width.toFloat() / 640f                 // 1 px nominal dalam mm gambar
        fun X(v: Double) = left + v.toFloat() * k
        fun Y(v: Double) = top + v.toFloat() * k
        fun w(t: Double, defPx: Float) = (if (t > 0) t.toFloat() else defPx * u) * k
        val ink = Color.BLACK; val accent = Color.rgb(31, 78, 95)
        fun stroke(col: Int, sw: Float, dash: FloatArray? = null) = Paint().apply {
            color = col; style = Paint.Style.STROKE; strokeWidth = sw; isAntiAlias = true; strokeCap = Paint.Cap.ROUND
            if (dash != null) pathEffect = DashPathEffect(dash, 0f)
        }
        fun fill(col: Int) = Paint().apply { color = col; style = Paint.Style.FILL; isAntiAlias = true }
        val conc = Color.rgb(236, 236, 236); val dark = Color.rgb(187, 187, 187); val thin = Color.rgb(85, 85, 85)
        for (it in d.items) when (it) {
            is ReportLine.Drawing.Rect -> {
                val r = it.r.toFloat() * k
                when (it.pen) {
                    ReportLine.Drawing.Pen.CONCRETE, ReportLine.Drawing.Pen.DARK -> {
                        c.drawRoundRect(X(it.x), Y(it.y), X(it.x + it.w), Y(it.y + it.h), r, r, fill(if (it.pen == ReportLine.Drawing.Pen.DARK) dark else conc))
                        c.drawRoundRect(X(it.x), Y(it.y), X(it.x + it.w), Y(it.y + it.h), r, r, stroke(ink, w(0.0, 1.4f)))
                    }
                    ReportLine.Drawing.Pen.STIRRUP -> c.drawRoundRect(X(it.x), Y(it.y), X(it.x + it.w), Y(it.y + it.h), r, r, stroke(accent, w(it.t, 2f)))
                    else -> c.drawRect(X(it.x), Y(it.y), X(it.x + it.w), Y(it.y + it.h), stroke(thin, w(0.0, 1f)))
                }
            }
            is ReportLine.Drawing.Circle -> when (it.pen) {
                ReportLine.Drawing.Pen.BAR -> c.drawCircle(X(it.cx), Y(it.cy), it.r.toFloat() * k, fill(ink))
                ReportLine.Drawing.Pen.CONCRETE -> {
                    c.drawCircle(X(it.cx), Y(it.cy), it.r.toFloat() * k, fill(conc))
                    c.drawCircle(X(it.cx), Y(it.cy), it.r.toFloat() * k, stroke(ink, w(0.0, 1.4f)))
                }
                ReportLine.Drawing.Pen.STIRRUP -> c.drawCircle(X(it.cx), Y(it.cy), it.r.toFloat() * k, stroke(accent, w(it.t, 2f)))
                else -> c.drawCircle(X(it.cx), Y(it.cy), it.r.toFloat() * k, stroke(thin, w(0.0, 1f)))
            }
            is ReportLine.Drawing.Line -> {
                val p = when (it.pen) {
                    ReportLine.Drawing.Pen.STIRRUP -> stroke(accent, w(it.t, 1.2f))
                    ReportLine.Drawing.Pen.THIN -> stroke(thin, w(it.t, 0.8f))
                    ReportLine.Drawing.Pen.HIDDEN -> stroke(ink, w(it.t, 1.2f), floatArrayOf(7 * u * k, 4 * u * k))
                    ReportLine.Drawing.Pen.SOIL -> stroke(ink, w(it.t, 1.2f), floatArrayOf(14 * u * k, 3 * u * k))
                    else -> stroke(ink, w(it.t, 1.2f))
                }
                c.drawLine(X(it.x1), Y(it.y1), X(it.x2), Y(it.y2), p)
            }
            is ReportLine.Drawing.Text -> {
                val p = Paint().apply {
                    color = ink; isAntiAlias = true; textSize = it.size.toFloat() * k; isFakeBoldText = it.bold
                    textAlign = when (it.anchor) { "start" -> Paint.Align.LEFT; "end" -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
                }
                c.drawText(it.text, X(it.x), Y(it.y), p)
            }
        }
    }

    private fun fmtAxis(v: Double): String = if (abs(v) >= 1000) String.format("%.0f", v) else String.format("%.0f", v)
}
