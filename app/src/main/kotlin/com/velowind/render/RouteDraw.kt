package com.velowind.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.velowind.route.RouteChart
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The route forecast field, in the Karoo look: wind along the route (tailwind green above the line,
 * headwind orange below, crosswind stretches as a white bar on the line) and rain along the route
 * (darker blue = heavier). The arrow is you; the part already ridden is dimmed. Under the charts:
 * the start, and the distance and clock time you reach the middle and the end. Short fields keep
 * the wind chart with a thin rain strip under it.
 */
object RouteDraw {
    private const val MIN_TEXT = 14f

    private fun paint(color: Int, size: Float = 0f, face: Typeface = Fonts.title) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = face
    }

    private fun alpha(color: Int, a: Int) = Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))

    fun draw(c: Canvas, w: Int, h: Int, p: Palette, chart: RouteChart) {
        c.drawColor(p.bg)
        val hd = Draw.header(c, w, h, p, Icon.ROUTE_CHART, "Route forecast")
        val pad = hd.pad
        val ls = maxOf(11f, hd.titleSize * 0.58f)
        val tsz = (hd.titleSize * 0.62f).coerceIn(12f, 16f)
        val left = pad
        val right = w - pad
        val axis = h - pad * 0.7f
        val short = h < 260
        val n = chart.distM.size
        if (n < 2 || chart.lengthM <= 0) return
        fun xAt(d: Double) = left + ((d / chart.lengthM).toFloat().coerceIn(0f, 1f)) * (right - left)
        val lp = paint(p.muted, ls, Fonts.label).apply { letterSpacing = 0.04f }

        fun legend(y: Float, items: List<Pair<Int, String>>) {
            var x = left
            for ((col, word) in items) {
                c.drawCircle(x + ls * 0.35f, y - ls * 0.36f, ls * 0.33f, paint(col))
                val text = word.uppercase(Locale.getDefault())
                c.drawText(text, x + ls * 0.95f, y, lp)
                x += ls * 0.95f + lp.measureText(text) + ls * 0.9f
            }
        }
        val windItems = listOf(p.green to "tail", p.orange to "head", p.cross to "cross")
        legend(hd.bottom + ls * 1.0f, if (short) windItems + (p.rainHeavy to "rain") else windItems)

        val windTop = hd.bottom + ls * 2.4f + pad * 0.4f
        val strip = max(8f, h * 0.06f)
        val windBottom: Float
        var rainTop = 0f
        var rainBottom = 0f
        if (short) {
            windBottom = axis - tsz * 1.4f - strip - pad * 0.6f
        } else {
            val inner = axis - tsz * 1.4f - hd.bottom
            windBottom = hd.bottom + inner * 0.58f
            rainTop = windBottom + ls * 1.6f + pad * 1.2f
            rainBottom = axis - tsz * 1.4f
        }
        if (windBottom - windTop < 10) return

        // Wind.
        val mid = (windTop + windBottom) / 2
        val amp = (windBottom - windTop) / 2 * 0.92f
        val maxAbs = max(10.0, chart.headwindKmh.maxOf { abs(it) })
        val pts = chart.distM.indices.map { i -> xAt(chart.distM[i]) to (mid + (chart.headwindKmh[i] / maxAbs).toFloat() * amp) }
        val curve = smooth(pts)
        val area = Path(curve).apply { lineTo(right, mid); lineTo(left, mid); close() }
        val fill = paint(Color.BLACK).apply {
            shader = LinearGradient(
                0f, mid - amp, 0f, mid + amp,
                intArrayOf(alpha(p.green, 205), alpha(p.green, 25), alpha(p.orange, 25), alpha(p.orange, 205)),
                floatArrayOf(0f, 0.5f, 0.5f, 1f), Shader.TileMode.CLAMP,
            )
        }
        c.drawLine(left, mid, right, mid, paint(p.line).apply { strokeWidth = 2f })
        c.drawPath(area, fill)
        val stroke = paint(Color.BLACK).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(3f, hd.titleSize * 0.15f)
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(0f, mid - amp, 0f, mid + amp, intArrayOf(p.green, p.green, p.orange, p.orange), floatArrayOf(0f, 0.5f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawPath(curve, stroke)
        // Crosswind stretches: a bar on the line.
        val step = (right - left) / (n - 1)
        val crossPaint = paint(p.cross).apply { strokeWidth = max(4f, hd.titleSize * 0.22f); strokeCap = Paint.Cap.ROUND }
        var i = 0
        while (i < n) {
            if (chart.cross.getOrElse(i) { false }) {
                var j = i
                while (j + 1 < n && chart.cross.getOrElse(j + 1) { false }) j++
                c.drawLine((xAt(chart.distM[i]) - step * 0.4f).coerceAtLeast(left), mid, (xAt(chart.distM[j]) + step * 0.4f).coerceAtMost(right), mid, crossPaint)
                i = j + 1
            } else i++
        }

        // Rain: a chart in tall fields, a strip in short ones.
        val rainColor = { mm: Double -> if (mm < 0.1) p.line else Palette.mix(p.rainLight, p.rainHeavy, (0.25 + 0.75 * mm / 1.4).toFloat()) }
        val sections: List<Pair<Float, Float>>
        if (short) {
            val sy = windBottom + pad * 0.6f
            for (k in 0 until n) {
                val x1 = max(left, xAt(chart.distM[k]) - step / 2)
                val x2 = min(right, xAt(chart.distM[k]) + step / 2)
                c.drawRect(RectF(x1, sy, x2 + 0.5f, sy + strip), paint(rainColor(chart.rainMm[k])))
            }
            sections = listOf(windTop to sy + strip)
        } else {
            legend(windBottom + ls * 1.6f + pad * 0.4f, listOf(p.rainLight to "light", p.rainHeavy to "heavy"))
            val maxMm = max(1.0, chart.rainMm.maxOrNull() ?: 0.0)
            val span = rainBottom - rainTop
            val rp = chart.distM.indices.map { k -> xAt(chart.distM[k]) to (rainBottom - (chart.rainMm[k] / maxMm).toFloat() * span * 0.95f) }
            val rc = smooth(rp)
            val ra = Path(rc).apply { lineTo(right, rainBottom); lineTo(left, rainBottom); close() }
            c.drawLine(left, rainBottom, right, rainBottom, paint(p.line).apply { strokeWidth = 2f })
            c.drawPath(ra, paint(Color.BLACK).apply { shader = LinearGradient(0f, rainBottom, 0f, rainTop, p.rainLight, p.rainHeavy, Shader.TileMode.CLAMP) })
            sections = listOf(windTop to windBottom + 4, rainTop to rainBottom)
        }

        // Ridden part dimmed, then the arrow marking you.
        val you = xAt(chart.progressM)
        val dash = paint(p.text).apply {
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(5f, 6f), 0f)
            alpha = 180
        }
        for ((y1, y2) in sections) {
            c.drawRect(RectF(left, y1 - 2, you, y2 + 2), paint(alpha(p.bg, 140)))
            c.drawLine(you, y1, you, y2, dash)
        }
        val a = hd.titleSize * 0.32f
        val tri = Path().apply { moveTo(you - a, windTop - a * 1.6f); lineTo(you + a, windTop - a * 1.6f); lineTo(you, windTop); close() }
        c.drawPath(tri, paint(p.text))

        // Start, then distance and arrival time at the middle and the end.
        val kp = paint(p.muted, tsz)
        fun etaAt(d: Double): String {
            if (chart.etaSec.size != n) return ""
            val k = chart.distM.indices.minBy { abs(chart.distM[it] - d) }
            return " · " + Draw.clock(chart.etaSec[k], chart.utcOffsetSeconds)
        }
        kp.textAlign = Paint.Align.LEFT
        c.drawText(km(0.0), left, axis, kp)
        if (w >= 360) {
            kp.textAlign = Paint.Align.CENTER
            c.drawText(km(chart.lengthM / 2) + etaAt(chart.lengthM / 2), (left + right) / 2, axis, kp)
        }
        kp.textAlign = Paint.Align.RIGHT
        c.drawText(km(chart.lengthM) + etaAt(chart.lengthM), right, axis, kp)
    }

    private fun km(m: Double) = "%.0f km".format(Locale.getDefault(), m / 1000)

    /** Smooth curve through the points (Catmull-Rom as cubic Béziers). */
    private fun smooth(pts: List<Pair<Float, Float>>): Path {
        val path = Path()
        path.moveTo(pts[0].first, pts[0].second)
        for (i in 0 until pts.size - 1) {
            val p0 = pts[if (i > 0) i - 1 else i]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[if (i + 2 < pts.size) i + 2 else i + 1]
            path.cubicTo(
                p1.first + (p2.first - p0.first) / 6, p1.second + (p2.second - p0.second) / 6,
                p2.first - (p3.first - p1.first) / 6, p2.second - (p3.second - p1.second) / 6,
                p2.first, p2.second,
            )
        }
        return path
    }
}
