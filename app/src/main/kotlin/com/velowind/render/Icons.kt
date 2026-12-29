package com.velowind.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Small line icons drawn top-left on each field, on a 24-unit box, like the Karoo's own field icons. */
enum class Icon { WIND, RAIN, TEMP, SUN, SPEED, ROUTE, CLOCK, POWER, AIR, ROUTE_CHART }

object Icons {
    fun draw(c: Canvas, icon: Icon, x: Float, y: Float, size: Float, color: Int) {
        val s = size / 24f
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = Paint.Style.STROKE; strokeWidth = 2.2f * s
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        fun X(v: Float) = x + v * s
        fun Y(v: Float) = y + v * s
        fun circle(cx: Float, cy: Float, r: Float, p: Paint = stroke) = c.drawCircle(X(cx), Y(cy), r * s, p)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(X(x1), Y(y1), X(x2), Y(y2), stroke)
        fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float) =
            c.drawArc(RectF(X(cx - r), Y(cy - r), X(cx + r), Y(cy + r)), start, sweep, false, stroke)
        when (icon) {
            Icon.WIND -> {
                line(3f, 8f, 14f, 8f); arc(14f, 5f, 3f, 90f, -270f)
                line(3f, 12f, 18f, 12f); arc(18f, 15f, 3f, -90f, 270f)
                line(3f, 16f, 10f, 16f)
            }
            Icon.RAIN -> c.drawPath(Path().apply {
                moveTo(X(12f), Y(3f)); cubicTo(X(12f), Y(3f), X(5f), Y(11f), X(5f), Y(15f))
                cubicTo(X(5f), Y(24f), X(19f), Y(24f), X(19f), Y(15f)); cubicTo(X(19f), Y(11f), X(12f), Y(3f), X(12f), Y(3f)); close()
            }, stroke)
            Icon.TEMP -> {
                c.drawRoundRect(RectF(X(10f), Y(3f), X(14f), Y(15f)), 2f * s, 2f * s, stroke)
                circle(12f, 18f, 3.5f)
            }
            Icon.SUN -> {
                circle(12f, 12f, 4f)
                for ((a, b) in listOf(12f to 2f, 12f to 22f, 2f to 12f, 22f to 12f)) line(a, b, a + (12f - a) * 0.25f, b + (12f - b) * 0.25f)
                line(5f, 5f, 6.8f, 6.8f); line(19f, 19f, 17.2f, 17.2f); line(5f, 19f, 6.8f, 17.2f); line(19f, 5f, 17.2f, 6.8f)
            }
            Icon.SPEED -> { arc(12f, 16f, 8f, 180f, 180f); line(12f, 16f, 17f, 10f) }
            Icon.ROUTE -> {
                circle(6f, 6f, 2.5f); circle(18f, 18f, 2.5f)
                c.drawPath(Path().apply {
                    moveTo(X(8.5f), Y(6f)); lineTo(X(15f), Y(6f)); arcTo(RectF(X(12f), Y(6f), X(18f), Y(12f)), -90f, 180f)
                    lineTo(X(9f), Y(12f)); arcTo(RectF(X(6f), Y(12f), X(12f), Y(18f)), -90f, -180f); lineTo(X(15.5f), Y(18f))
                }, stroke)
            }
            Icon.CLOCK -> { circle(12f, 12f, 9f); line(12f, 7f, 12f, 12f); line(12f, 12f, 15f, 14f) }
            Icon.POWER -> c.drawPath(Path().apply {
                moveTo(X(13f), Y(2f)); lineTo(X(4f), Y(14f)); lineTo(X(11f), Y(14f)); lineTo(X(9f), Y(22f))
                lineTo(X(18f), Y(10f)); lineTo(X(11f), Y(10f)); close()
            }, fill)
            Icon.AIR -> { arc(9f, 13f, 5f, 90f, 180f); arc(14f, 10f, 5.5f, 180f, 180f); arc(17f, 14f, 4f, -90f, 180f); line(9f, 18f, 17f, 18f) }
            Icon.ROUTE_CHART -> c.drawPath(Path().apply {
                moveTo(X(3f), Y(17f)); lineTo(X(8f), Y(10f)); lineTo(X(13f), Y(14f)); lineTo(X(21f), Y(5f))
            }, stroke)
        }
    }
}
