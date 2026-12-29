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
 * The route forecast field: wind along the route (tailwind green above the line, headwind orange below)
 * and rain along the route (darker blue = heavier), both as continuous curves. The arrow is you;
 * the part already ridden is dimmed. Start, middle and end distance under each chart.
 */
object RouteDraw {
    private val medium: Typeface get() = Fonts.title
    private const val MIN_TEXT = 14f

    private fun paint(color: Int, size: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = medium
    }

    private fun alpha(color: Int, a: Int) = Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))

    fun draw(c: Canvas, w: Int, h: Int, p: Palette, chart: RouteChart) {
        c.drawColor(p.bg)
        val pad = min(w, h) * 0.05f
        val text = (h * 0.045f).coerceIn(MIN_TEXT, 22f)
        // Tall fields get both charts; short ones only the wind.
        val both = h >= 260
        val kmRow = text * 1.6f
        val headRow = text * 1.6f
        val inner = h - 2 * pad
        val windH = if (both) inner * 0.58f else inner
        var y = pad
        section(c, w, pad, y, windH, kmRow, headRow, text, p, "Wind", chart, wind = true)
        y += windH
        if (both) section(c, w, pad, y + pad * 0.5f, inner - windH - pad * 0.5f, kmRow, headRow, text, p, "Rain", chart, wind = false)
    }

    private fun section(
        c: Canvas, w: Int, pad: Float, top: Float, height: Float, kmRow: Float, headRow: Float, text: Float,
        p: Palette, title: String, chart: RouteChart, wind: Boolean,
    ) {
        // Title top right in the Karoo's style, with its icon; legend top left.
        val tp = paint(p.text, text * 1.25f).apply { textAlign = Paint.Align.RIGHT }
        val name = "Route $title".uppercase(Locale.getDefault())
        c.drawText(name, w - pad, top + text * 1.05f, tp)
        Icons.draw(c, if (wind) Icon.WIND else Icon.RAIN, w - pad - tp.measureText(name) - text * 1.6f, top - text * 0.05f, text * 1.3f, p.icon)
        val legend = if (wind) listOf(p.green to "Tail", p.orange to "Head") else listOf(p.rainLight to "light", p.rainHeavy to "heavy")
        var lx = pad
        val lt = paint(p.muted, text * 0.9f)
        for ((col, word) in legend) {
            c.drawCircle(lx + text * 0.3f, top + text * 0.65f, text * 0.3f, paint(col))
            lx += text * 0.85f
            c.drawText(word, lx, top + text, lt)
            lx += lt.measureText(word) + text * 0.8f
        }

        val left = pad
        val right = w - pad
        val chartTop = top + headRow + text * 0.6f
        val chartBottom = top + height - kmRow
        if (chartBottom - chartTop < 10) return
        val n = chart.distM.size
        if (n < 2 || chart.lengthM <= 0) return
        fun xAt(d: Double) = left + ((d / chart.lengthM).toFloat().coerceIn(0f, 1f)) * (right - left)

        if (wind) {
            val mid = (chartTop + chartBottom) / 2
            val amp = (chartBottom - chartTop) / 2 * 0.92f
            val maxAbs = max(10.0, chart.headwindKmh.maxOf { abs(it) })
            // Tailwind (negative headwind) goes up.
            val pts = chart.distM.indices.map { i -> xAt(chart.distM[i]) to (mid + (chart.headwindKmh[i] / maxAbs).toFloat() * amp) }
            val curve = smooth(pts)
            val area = Path(curve).apply { lineTo(right, mid); lineTo(left, mid); close() }
            val fill = paint(Color.BLACK).apply {
                shader = LinearGradient(
                    0f, mid - amp, 0f, mid + amp,
                    intArrayOf(alpha(p.green, 210), alpha(p.green, 25), alpha(p.orange, 25), alpha(p.orange, 210)),
                    floatArrayOf(0f, 0.5f, 0.5f, 1f), Shader.TileMode.CLAMP,
                )
            }
            c.drawLine(left, mid, right, mid, paint(p.line).apply { strokeWidth = 2f })
            c.drawPath(area, fill)
            val stroke = paint(Color.BLACK).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(3f, text * 0.18f)
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(0f, mid - amp, 0f, mid + amp, intArrayOf(p.green, p.green, p.orange, p.orange), floatArrayOf(0f, 0.5f, 0.5f, 1f), Shader.TileMode.CLAMP)
            }
            c.drawPath(curve, stroke)
        } else {
            val maxMm = max(1.0, chart.rainMm.maxOrNull() ?: 0.0)
            val span = chartBottom - chartTop
            val pts = chart.distM.indices.map { i -> xAt(chart.distM[i]) to (chartBottom - (chart.rainMm[i] / maxMm).toFloat() * span * 0.95f) }
            val curve = smooth(pts)
            val area = Path(curve).apply { lineTo(right, chartBottom); lineTo(left, chartBottom); close() }
            val fill = paint(Color.BLACK).apply {
                shader = LinearGradient(0f, chartBottom, 0f, chartTop, p.rainLight, p.rainHeavy, Shader.TileMode.CLAMP)
            }
            c.drawLine(left, chartBottom, right, chartBottom, paint(p.line).apply { strokeWidth = 2f })
            c.drawPath(area, fill)
        }

        // Ridden part dimmed, then the arrow marking you.
        val you = xAt(chart.progressM)
        c.drawRect(RectF(left, chartTop - 2, you, chartBottom + 2), paint(alpha(p.bg, 130)))
        val dash = paint(p.text).apply {
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(5f, 6f), 0f)
            alpha = 160
        }
        c.drawLine(you, chartTop, you, chartBottom, dash)
        val tri = Path().apply {
            val s = text * 0.55f
            moveTo(you - s, chartTop - s * 1.6f); lineTo(you + s, chartTop - s * 1.6f); lineTo(you, chartTop); close()
        }
        c.drawPath(tri, paint(p.text))

        // Start, middle and end distance.
        val kp = paint(p.muted, text * 0.9f)
        val ky = top + height - kmRow * 0.25f
        kp.textAlign = Paint.Align.LEFT
        c.drawText(km(0.0), left, ky, kp)
        kp.textAlign = Paint.Align.CENTER
        c.drawText(km(chart.lengthM / 2), (left + right) / 2, ky, kp)
        kp.textAlign = Paint.Align.RIGHT
        c.drawText(km(chart.lengthM), right, ky, kp)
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
