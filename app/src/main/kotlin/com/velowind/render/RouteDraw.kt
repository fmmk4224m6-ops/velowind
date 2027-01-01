package com.velowind.render

import android.graphics.Canvas
import android.graphics.Color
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
import kotlin.math.roundToInt

/**
 * The route forecast field, in the Karoo look, for the road ahead only: the chart starts where you
 * are now. Wind along the route is green above the line for tailwind and orange below it for headwind,
 * with a bar on the line where it comes from the side. The words TAIL, HEAD and CROSS stand in the
 * chart where each is strongest. Under it the rain (darker blue = heavier), and the distance to go
 * with the clock time you arrive. Low fields show the rain as a strip.
 */
object RouteDraw {
    private fun paint(color: Int, size: Float = 0f, face: Typeface = Fonts.title) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = face
    }

    private fun alpha(color: Int, a: Int) = Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))

    fun draw(c: Canvas, w: Int, h: Int, p: Palette, full: RouteChart) {
        val chart = full.ahead()
        c.drawColor(p.bg)
        val hd = Draw.header(c, w, h, p, Icon.ROUTE_CHART, "Wind ahead")
        val pad = hd.pad
        val ls = maxOf(11f, hd.titleSize * 0.7f)
        val tsz = (hd.titleSize * 0.78f).coerceIn(18f, 24f)
        val left = pad
        val right = w - pad
        val axis = h - pad * 0.7f
        val short = h < 260
        val n = chart.distM.size
        if (n < 2 || chart.lengthM <= 0) return
        fun xAt(d: Double) = left + ((d / chart.lengthM).toFloat().coerceIn(0f, 1f)) * (right - left)
        val lp = paint(p.muted, ls, Fonts.label).apply { letterSpacing = 0.04f }

        val windTop = hd.bottom + pad * 0.8f
        val strip = max(14f, h * 0.09f)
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
        if (windBottom - windTop < 24) {
            val q = paint(p.text, ls).apply { textAlign = Paint.Align.CENTER }
            val y = (hd.bottom + h) / 2
            c.drawText("Needs a", w / 2f, y, q)
            c.drawText("bigger field", w / 2f, y + ls * 1.2f, q)
            return
        }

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
        // Crosswind stretches: a bar on the line, half way to the neighbouring points.
        fun from(k: Int) = if (k == 0) left else (xAt(chart.distM[k - 1]) + xAt(chart.distM[k])) / 2
        fun to(k: Int) = if (k == n - 1) right else (xAt(chart.distM[k]) + xAt(chart.distM[k + 1])) / 2
        val crossPaint = paint(p.cross).apply { strokeWidth = max(4f, hd.titleSize * 0.22f); strokeCap = Paint.Cap.ROUND }
        var widest = 0f to 0f
        var i = 0
        while (i < n) {
            if (chart.cross.getOrElse(i) { false }) {
                var j = i
                while (j + 1 < n && chart.cross.getOrElse(j + 1) { false }) j++
                c.drawLine(from(i), mid, to(j), mid, crossPaint)
                if (to(j) - from(i) > widest.second - widest.first) widest = from(i) to to(j)
                i = j + 1
            } else i++
        }

        // The words, on the empty side of the line, never over each other.
        val wp = paint(p.text, ls * 1.15f, Fonts.label)
        val taken = ArrayList<RectF>()
        fun tag(text: String, color: Int, at: Float, above: Boolean): Boolean {
            val tw = wp.measureText(text)
            val x = (at - tw / 2).coerceIn(left, max(left, right - tw))
            val y = if (above) mid - crossPaint.strokeWidth - 2f else mid + crossPaint.strokeWidth + wp.textSize * 0.8f
            val box = RectF(x - 6, y - wp.textSize, x + tw + 6, y)
            if (taken.any { it.left < box.right && box.left < it.right && it.top < box.bottom && box.top < it.bottom }) return false
            taken.add(box)
            // An edge in the background colour keeps the word readable where the curve passes.
            wp.color = p.bg; wp.style = Paint.Style.STROKE; wp.strokeWidth = ls * 0.3f
            c.drawText(text, x, y, wp)
            wp.color = color; wp.style = Paint.Style.FILL
            c.drawText(text, x, y, wp)
            return true
        }
        val hi = chart.headwindKmh.indices.maxBy { chart.headwindKmh[it] }
        val lo = chart.headwindKmh.indices.minBy { chart.headwindKmh[it] }
        fun kmh(k: Int) = abs(chart.headwindKmh[k]).roundToInt()
        if (chart.headwindKmh[hi] > WORTH_A_WORD) tag("HEAD ${kmh(hi)}", p.orange, xAt(chart.distM[hi]), above = true)
        if (chart.headwindKmh[lo] < -WORTH_A_WORD) tag("TAIL ${kmh(lo)}", p.green, xAt(chart.distM[lo]), above = false)
        if (widest.second > widest.first) {
            val at = (widest.first + widest.second) / 2
            if (!tag("CROSS", p.cross, at, above = true)) tag("CROSS", p.cross, at, above = false)
        }

        // Rain: a chart in tall fields, a strip in short ones.
        val rainColor = { mm: Double -> if (mm < 0.1) p.line else Palette.mix(p.rainLight, p.rainHeavy, (0.25 + 0.75 * mm / 1.4).toFloat()) }
        if (short) {
            val sy = windBottom + pad * 0.6f
            for (k in 0 until n) {
                c.drawRect(RectF(from(k), sy, to(k) + 0.5f, sy + strip), paint(rainColor(chart.rainMm[k])))
            }
        } else {
            c.drawText("RAIN", left, windBottom + ls * 1.6f + pad * 0.4f, lp)
            val maxMm = max(1.0, chart.rainMm.maxOrNull() ?: 0.0)
            val span = rainBottom - rainTop
            val rp = chart.distM.indices.map { k -> xAt(chart.distM[k]) to (rainBottom - (chart.rainMm[k] / maxMm).toFloat() * span * 0.95f) }
            val rc = smooth(rp)
            val ra = Path(rc).apply { lineTo(right, rainBottom); lineTo(left, rainBottom); close() }
            c.drawLine(left, rainBottom, right, rainBottom, paint(p.line).apply { strokeWidth = 2f })
            c.drawPath(ra, paint(Color.BLACK).apply { shader = LinearGradient(0f, rainBottom, 0f, rainTop, p.rainLight, p.rainHeavy, Shader.TileMode.CLAMP) })
        }

        // Where you are, then how far it still is and when you arrive.
        val kp = paint(p.muted, tsz)
        c.drawText("now", left, axis, kp)
        val room = right - left - kp.measureText("now") - pad
        val eta = chart.etaSec.lastOrNull()?.let { " · " + Draw.clock(it, chart.utcOffsetSeconds) } ?: ""
        val km = km(chart.lengthM)
        val end = listOf("$km to go$eta", "$km$eta", km).let { l -> l.firstOrNull { kp.measureText(it) <= room } ?: l.last() }
        kp.textAlign = Paint.Align.RIGHT
        c.drawText(end, right, axis, kp)
    }

    /** Head or tail parts under this many km/h get no word in the chart. */
    private const val WORTH_A_WORD = 5.0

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
