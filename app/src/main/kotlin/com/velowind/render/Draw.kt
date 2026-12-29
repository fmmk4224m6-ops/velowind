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
        val ts = min(w * 0.12f, h * 0.2f).coerceIn(MIN_TEXT, 30f)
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

    /** The second value of a field, bottom left: a number and a word, each with a shorter form for small fields. */
    data class Second(val value: String, val word: String, val shortWord: String = word, val wordColor: Int? = null, val pill: Boolean = false)

    /**
     * A Karoo-style number field: header on top, the main value big and bottom right, and an
     * optional second value smaller, bottom left. [fill] paints the whole field (power zones),
     * with black ink on it.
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
        val room = h - hd.bottom - pad * 0.6f
        var size = (room * 1.22f).coerceAtLeast(MIN_TEXT)
        val vp = paint(color ?: ink, size, light).apply { textAlign = Paint.Align.RIGHT }
        val sp = paint(if (fill != null) Color.BLACK else p.muted, 0f, light)
        val wp = paint(second?.wordColor ?: sp.color, 0f, medium)
        var word = second?.word ?: ""
        fun sizes() {
            vp.textSize = size
            sp.textSize = (size * 0.42f).coerceAtLeast(MIN_TEXT)
            wp.textSize = (sp.textSize * 0.62f).coerceAtLeast(MIN_TEXT * 0.8f)
        }
        val gap = pad * 0.6f
        fun secondW(): Float {
            if (second == null) return 0f
            val wordW = if (word.isEmpty()) 0f else wp.measureText(word) + (if (second.value.isEmpty()) 0f else sp.textSize * 0.15f)
            val inner = sp.measureText(second.value) + wordW
            return inner + (if (second.pill) sp.textSize * 0.8f else 0f) + gap
        }
        fun needed() = vp.measureText(value) + secondW()
        sizes()
        if (needed() > avail) word = second?.shortWord ?: ""
        if (needed() > avail) { size *= avail / needed(); sizes() }
        val baseline = h - pad * 0.75f
        c.drawText(value, w - pad, baseline, vp)
        if (second == null) return
        var x = pad
        if (second.pill) {
            val ph = sp.textSize * 1.25f
            val pw = secondW() - gap
            val top = baseline - sp.textSize * 0.72f - ph * 0.2f
            c.drawRoundRect(RectF(x, top - ph * 0.12f, x + pw, top + ph * 0.92f), ph / 2, ph / 2, paint(Color.BLACK))
            x += sp.textSize * 0.4f
        }
        val sBase = if (second.pill) baseline - sp.textSize * 0.05f else baseline
        if (second.pill) sp.color = second.wordColor ?: Color.WHITE
        c.drawText(second.value, x, sBase, sp)
        x += sp.measureText(second.value) + if (second.value.isEmpty()) 0f else sp.textSize * 0.15f
        if (word.isNotEmpty()) c.drawText(word, x, sBase, wp)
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
}
