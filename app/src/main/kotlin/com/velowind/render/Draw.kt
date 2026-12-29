package com.velowind.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.velowind.weather.RelativeWind
import com.velowind.weather.Weather
import com.velowind.weather.WindKind
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Everything a field needs to draw itself. [rel] is null while there is no GPS heading (e.g. standing still). */
data class FieldState(val weather: Weather?, val rel: RelativeWind?, val nowSec: Long)

object Draw {
    private val light: Typeface get() = Fonts.value
    private val medium: Typeface get() = Fonts.title

    private fun paint(color: Int, size: Float = 0f, face: Typeface = medium) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = face
    }

    fun kindColor(p: Palette, kind: WindKind?) = when (kind) {
        WindKind.HEAD -> p.orange
        WindKind.TAIL -> p.green
        null -> p.muted
    }

    /** Minutes-until-rain colour: red under 15 min, orange under 30, green otherwise. */
    fun soonColor(p: Palette, minutes: Int?) = when {
        minutes == null -> p.green
        minutes < 15 -> p.red
        minutes < 30 -> p.orange
        else -> p.green
    }

    /** Clock time (HH:mm) at the forecast location. */
    fun clock(epochSec: Long, utcOffsetSeconds: Int): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).apply { timeZone = SimpleTimeZone(utcOffsetSeconds * 1000, "forecast") }
            .format(Date(epochSec * 1000))

    fun background(c: Canvas, p: Palette) = c.drawColor(p.bg)

    /** A short note in place of the value (waiting for weather, no route…), under the field's header when it has one. */
    fun message(c: Canvas, w: Int, h: Int, p: Palette, text: String, icon: Icon? = null, title: String? = null) {
        background(c, p)
        val top = if (title != null) header(c, w, h, p, icon, title).bottom else 0f
        val tp = fit(paint(p.muted, min(w, h) * 0.12f, light).apply { textAlign = Paint.Align.CENTER }, text, w * 0.9f)
        c.drawText(text, w / 2f, (top + h) / 2f + tp.textSize / 3, tp)
    }


    /** Minimal tick-ring gauge: speed in the middle, an arc and dot from your heading (top) to where the wind comes from. */
    fun gauge(c: Canvas, cx: Float, cy: Float, radius: Float, p: Palette, speed: Double, rel: RelativeWind?) {
        val tickOuter = radius
        val n = 48
        val tp = paint(p.tick).apply { strokeCap = Paint.Cap.ROUND }
        for (i in 0 until n) {
            val a = Math.toRadians(i * 360.0 / n)
            val major = i % (n / 8) == 0
            val len = radius * if (major) 0.11f else 0.05f
            tp.color = if (major) p.tickMajor else p.tick
            tp.strokeWidth = radius * if (major) 0.025f else 0.015f
            c.drawLine(
                cx + (tickOuter * sin(a)).toFloat(), cy - (tickOuter * cos(a)).toFloat(),
                cx + ((tickOuter - len) * sin(a)).toFloat(), cy - ((tickOuter - len) * cos(a)).toFloat(), tp,
            )
        }
        val inner = radius * 0.78f
        val ring = paint(p.line).apply { style = Paint.Style.STROKE; strokeWidth = radius * 0.016f }
        c.drawCircle(cx, cy, inner, ring)

        // Your heading: a small triangle at the top.
        val tri = Path().apply {
            val top = cy - radius * 0.86f
            moveTo(cx, top); lineTo(cx + radius * 0.06f, top + radius * 0.1f); lineTo(cx - radius * 0.06f, top + radius * 0.1f); close()
        }
        c.drawPath(tri, paint(p.text))

        val color = kindColor(p, rel?.kind)
        if (rel != null) {
            val ang = rel.relativeAngle
            val sweep = if (ang <= 180) ang else ang - 360
            val arc = paint(color).apply { style = Paint.Style.STROKE; strokeWidth = radius * 0.04f; strokeCap = Paint.Cap.ROUND }
            c.drawArc(RectF(cx - inner, cy - inner, cx + inner, cy + inner), -90f, sweep.toFloat(), false, arc)
            val a = Math.toRadians(ang)
            c.drawCircle(cx + (inner * sin(a)).toFloat(), cy - (inner * cos(a)).toFloat(), radius * 0.075f, paint(color))
        }
        val np = paint(color, radius * 0.62f, light).apply { textAlign = Paint.Align.CENTER }
        c.drawText(speed.roundToInt().toString(), cx, cy + np.textSize * 0.3f, np)
        val up = paint(p.muted, (radius * 0.15f).coerceAtLeast(12f)).apply { textAlign = Paint.Align.CENTER }
        c.drawText("km/h", cx, cy + np.textSize * 0.3f + up.textSize * 1.3f, up)
    }

    /** The big wind field: gauge, plus words when there is room beside it. */
    fun windGauge(c: Canvas, w: Int, h: Int, p: Palette, s: FieldState) {
        val wx = s.weather ?: return message(c, w, h, p, "Waiting…", Icon.WIND, "Wind")
        background(c, p)
        val pad = min(w, h) * 0.06f
        val wide = w > h * 1.5f
        val r = (if (wide) min(h.toFloat(), w * 0.48f) else min(w, h).toFloat()) / 2f - pad
        val cx = if (wide) pad + r else w / 2f
        val cy = h / 2f
        gauge(c, cx, cy, r, p, wx.windSpeedKmh, s.rel)
        header(c, w, h, p, Icon.WIND, "Wind")
        if (!wide) return
        val x = cx + r + pad * 1.4f
        val room = w - x - pad
        val big = min(h * 0.2f, room / 4.2f)
        val kindWord = when (s.rel?.kind) { WindKind.HEAD -> "Headwind"; WindKind.TAIL -> "Tailwind"; null -> "No heading" }
        val side = (s.rel?.let { it.sideLabel } ?: "start riding").uppercase(Locale.getDefault())
        val sideP = fit(paint(p.muted, (big * 0.36f).coerceAtLeast(MIN_TEXT)).apply { letterSpacing = 0.08f }, side, room)
        val kindP = fit(paint(kindColor(p, s.rel?.kind), big, light), kindWord, room)
        val gust = "Gusts ${wx.gustKmh.roundToInt()} km/h"
        val gustP = fit(paint(p.muted, (big * 0.45f).coerceAtLeast(MIN_TEXT), light), gust, room)
        c.drawText(side, x, cy - big * 0.9f, sideP)
        c.drawText(kindWord, x, cy + big * 0.35f, kindP)
        c.drawText(gust, x, cy + big * 1.2f, gustP)
    }

    /** Shrinks [paint]'s text size until [text] fits in [maxW] pixels (never below 10 px). */
    private fun fit(paint: Paint, text: String, maxW: Float): Paint {
        val wNow = paint.measureText(text)
        if (wNow > maxW && wNow > 0) paint.textSize = (paint.textSize * maxW / wNow).coerceAtLeast(10f)
        return paint
    }

    /** Room left under a field's header. */
    data class Header(val pad: Float, val bottom: Float, val titleSize: Float)

    /**
     * The Karoo's field header: the icon top left and the title top right, in capitals, in the
     * Karoo's font. A long title wraps onto two lines and only then gets smaller.
     */
    fun header(c: Canvas, w: Int, h: Int, p: Palette, icon: Icon?, title: String, ink: Int = p.text, iconColor: Int = p.icon): Header {
        val pad = min(w, h) * 0.06f
        val ts = min(w * 0.125f, h * 0.19f).coerceIn(MIN_TEXT, 30f)
        val iconSize = ts * 1.0f
        val tp = paint(ink, ts, medium).apply { textAlign = Paint.Align.RIGHT }
        val text = title.uppercase(Locale.getDefault())
        val room = w - 2 * pad - (if (icon != null) iconSize + pad * 0.6f else 0f)
        var lines = listOf(text)
        if (tp.measureText(text) > room && text.contains(' ')) {
            // Split where the two lines come out most even.
            val words = text.split(' ')
            lines = (1 until words.size).map { k -> listOf(words.take(k).joinToString(" "), words.drop(k).joinToString(" ")) }
                .minBy { l -> l.maxOf { tp.measureText(it) } }
        }
        val widest = lines.maxOf { tp.measureText(it) }
        if (widest > room) tp.textSize = (ts * room / widest).coerceAtLeast(10f)
        val lh = tp.textSize * 1.02f
        var y = pad + tp.textSize * 0.82f
        for (l in lines) { c.drawText(l, w - pad, y, tp); y += lh }
        if (icon != null) Icons.draw(c, icon, pad, pad, iconSize, iconColor)
        return Header(pad, pad + lh * lines.size, tp.textSize)
    }

    /**
     * The second value of a field: a small [word] label (GUST, AIR, ETA) over its [value].
     * [wordColor] colours the value (and the label, for wind). [arrowDeg] adds a small arrow
     * showing where the wind blows: the angle it comes from relative to your heading.
     * [pill] puts it in a black tag, for fields filled with a zone colour.
     * An empty [value] shows the word as the value ("low", "dry").
     */
    data class Second(
        val value: String, val word: String, val shortWord: String = word, val wordColor: Int? = null,
        val pill: Boolean = false, val arrowDeg: Double? = null,
    )

    /**
     * A Karoo-style number field: header on top, the main value big and bottom right, and an
     * optional second value bottom left. In narrow fields, or where it would squeeze the main
     * value, the second value moves up under the title instead. [fill] paints the whole field
     * (power zones), with black ink on it.
     */
    fun number(
        c: Canvas, w: Int, h: Int, p: Palette, icon: Icon?, title: String, value: String, color: Int? = null,
        second: Second? = null, fill: Int? = null,
    ) {
        if (fill != null) c.drawColor(fill) else background(c, p)
        val ink = if (fill != null) Color.BLACK else p.text
        val hd = header(c, w, h, p, icon, title, ink, if (fill != null) Color.BLACK else p.icon)
        val pad = hd.pad
        val avail = w - 2 * pad
        val room = h - hd.bottom - pad * 0.3f
        val vp = paint(color ?: ink, 10f, Fonts.value).apply { textAlign = Paint.Align.RIGHT }
        // Size the number to the height left, then to the width.
        fun fitWidth(size: Float, width: Float): Float {
            vp.textSize = size
            val vw = vp.measureText(value)
            return if (vw > width && vw > 0) size * width / vw else size
        }
        val tall = (room * 1.08f).coerceAtLeast(MIN_TEXT)
        val baseline = h - pad * 0.55f
        if (second == null) {
            vp.textSize = fitWidth(tall, avail)
            c.drawText(value, w - pad, baseline, vp)
            return
        }

        val wordOnly = second.value.isEmpty()
        val shown = if (wordOnly) second.word else second.value
        val label = if (wordOnly) "" else second.word.uppercase(Locale.getDefault())
        val labelInk = when {
            second.pill && second.wordColor != null -> second.wordColor
            second.arrowDeg != null && second.wordColor != null -> second.wordColor
            fill != null -> Color.BLACK
            else -> p.muted
        }
        val valueInk = second.wordColor ?: if (second.pill) Color.WHITE else ink
        val lp = paint(labelInk, 10f, Fonts.label).apply { letterSpacing = 0.04f }
        val sp = paint(valueInk, 10f, Fonts.value)
        val arrowW = { ls: Float -> if (second.arrowDeg != null) ls * 1.2f else 0f }
        val pillPad = { vs: Float -> if (second.pill) vs * 0.28f else 0f }

        // Beside the number: label over value, bottom left.
        val ls = (hd.titleSize * 0.62f).coerceAtLeast(11f)
        val vs = (tall * 0.40f).coerceIn(16f, room * 0.42f)
        lp.textSize = ls; sp.textSize = vs
        val sideW = maxOf(lp.measureText(label) + arrowW(ls), sp.measureText(shown)) + 2 * pillPad(vs) + pad * 0.8f
        val sideSize = fitWidth(tall, avail - sideW)
        if (w >= NARROW && sideSize >= tall * 0.8f) {
            vp.textSize = sideSize
            c.drawText(value, w - pad, baseline, vp)
            val boxW = sideW - pad * 0.8f
            val boxH = ls * 1.25f + vs * 0.78f
            val bottom = baseline
            if (second.pill) {
                val pp = pillPad(vs)
                c.drawRoundRect(RectF(pad, bottom - boxH - pp * 1.1f, pad + boxW, bottom + pp * 0.5f), vs * 0.35f, vs * 0.35f, paint(Color.BLACK))
            }
            val x = pad + pillPad(vs)
            val labelBase = bottom - vs * 0.78f - ls * 0.3f
            drawLabel(c, x, labelBase, ls, label, lp, second.arrowDeg)
            c.drawText(shown, x, bottom - (if (second.pill) pillPad(vs) * 0.2f else 0f), sp)
            return
        }

        // Narrow: one line under the title ("27 GUST"), then the number below it at full width.
        val ls2 = (hd.titleSize * 0.62f).coerceAtLeast(11f)
        val vs2 = (hd.titleSize * 1.2f).coerceAtLeast(16f)
        lp.textSize = ls2; sp.textSize = vs2
        val gap = vs2 * 0.18f
        val lineW = sp.measureText(shown) + (if (label.isEmpty()) 0f else gap + arrowW(ls2) + lp.measureText(label))
        val pp = pillPad(vs2)
        val lineTop = hd.bottom + pad * 0.3f
        val lineBase = lineTop + pp * 0.6f + vs2 * 0.74f
        if (second.pill) {
            c.drawRoundRect(RectF(pad, lineTop, pad + lineW + 2 * pp, lineBase + pp * 0.7f), vs2 * 0.35f, vs2 * 0.35f, paint(Color.BLACK))
        }
        var x = pad + pp
        c.drawText(shown, x, lineBase, sp)
        x += sp.measureText(shown) + gap
        if (label.isNotEmpty()) drawLabel(c, x, lineBase, ls2, label, lp, second.arrowDeg)
        val below = h - (lineBase + pp * 0.7f) - pad * 0.3f
        vp.textSize = fitWidth((below * 1.12f).coerceAtLeast(MIN_TEXT), avail)
        c.drawText(value, w - pad, baseline, vp)
    }

    /** A small label, with the wind arrow in front of it when [arrowDeg] is set. */
    private fun drawLabel(c: Canvas, x: Float, base: Float, ls: Float, label: String, lp: Paint, arrowDeg: Double?) {
        var lx = x
        if (arrowDeg != null) {
            windArrow(c, lx + ls * 0.5f, base - ls * 0.36f, ls * 0.55f, arrowDeg, lp.color)
            lx += ls * 1.2f
        }
        c.drawText(label, lx, base, lp)
    }

    /**
     * A small filled arrow showing where the wind blows, seen from above with you riding up the
     * screen. [fromDeg] is where the wind comes from relative to your heading (0 = ahead).
     */
    fun windArrow(c: Canvas, cx: Float, cy: Float, r: Float, fromDeg: Double, color: Int) {
        val path = Path().apply {
            moveTo(0f, -r); lineTo(r * 0.78f, r); lineTo(0f, r * 0.55f); lineTo(-r * 0.78f, r); close()
        }
        c.save()
        c.translate(cx, cy)
        c.rotate((fromDeg + 180.0).toFloat())
        c.drawPath(path, paint(color))
        c.restore()
    }

    /** Rain in the next 2 hours: pill bars that get darker as the rain gets heavier, with clock times below. */
    fun rain(c: Canvas, w: Int, h: Int, p: Palette, s: FieldState) {
        val wx = s.weather ?: return message(c, w, h, p, "Waiting…", Icon.RAIN, "Rain 2 h")
        background(c, p)
        // Narrow fields (half the screen width or less) show fewer times.
        val compact = w < 320
        val hd = header(c, w, h, p, Icon.RAIN, "Rain 2 h")
        val pad = hd.pad
        val textSize = (hd.titleSize * 0.95f).coerceAtLeast(MIN_TEXT)
        val mins = wx.minutesUntilRain(s.nowSec)
        val (lead, value) = when {
            mins == null -> "Dry for " to "2 h"
            mins == 0 -> "" to "Raining now"
            else -> (if (compact) "Rain in " else "Starts in ") to "$mins min"
        }
        val top = hd.bottom + textSize * 0.95f
        val vp = paint(soonColor(p, mins), textSize, medium)
        val hp = paint(p.text, textSize, light)
        c.drawText(lead, pad, top, hp)
        c.drawText(value, pad + hp.measureText(lead), top, vp)

        val timeSize = (h * 0.075f).coerceIn(MIN_TEXT * 0.9f, 22f)
        val chartTop = top + textSize * 0.6f
        val chartBottom = h - pad - timeSize * 1.5f
        val chartH = chartBottom - chartTop
        val slots = wx.rain
        if (slots.isEmpty() || chartH <= 0) return
        val gap = w * 0.015f
        val barW = (w - 2 * pad - gap * (slots.size - 1)) / slots.size
        val bar = paint(p.line)
        slots.forEachIndexed { i, slot ->
            val dry = slot.mm < Weather.RAIN_THRESHOLD_MM
            val f = (slot.mm / HEAVY_MM).toFloat().coerceIn(0f, 1f)
            val bh = if (dry) min(barW * 0.4f, chartH * 0.15f) else maxOf(min(barW, chartH * 0.3f), chartH * (0.15f + 0.85f * f))
            bar.color = if (dry) p.line else Palette.mix(p.rainLight, p.rainHeavy, 0.25f + 0.75f * f)
            val x = pad + i * (barW + gap)
            val r = min(barW / 2, bh / 2)
            c.drawRoundRect(RectF(x, chartBottom - bh, x + barW, chartBottom), r, r, bar)
        }
        // Clock times under the chart.
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault()).apply {
            timeZone = SimpleTimeZone(wx.utcOffsetSeconds * 1000, "forecast")
        }
        val tp = paint(p.muted, timeSize)
        val n = slots.size
        val marks = if (compact) listOf(0, n / 2, n) else (0..n step 2).toList()
        for (i in marks) {
            val t = if (i < n) slots[i].time else slots.last().time + 900
            tp.textAlign = when (i) { 0 -> Paint.Align.LEFT; n -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
            val x = if (i == n) w - pad else pad + i * (barW + gap) - if (i == 0) 0f else gap / 2
            c.drawText(fmt.format(Date(t * 1000)), x, h - pad, tp)
        }
    }

    /** 2 mm in 15 minutes is drawn as the darkest blue. */
    private const val HEAVY_MM = 2.0

    /** Smallest text drawn, in pixels, so small fields stay readable. */
    private const val MIN_TEXT = 14f
    /** Below this width (in pixels) a field counts as narrow: three across the Karoo's screen. */
    private const val NARROW = 200
}
