package com.velowind.render

import android.graphics.Canvas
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
    private val light: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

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

    fun message(c: Canvas, w: Int, h: Int, p: Palette, text: String) {
        background(c, p)
        val tp = paint(p.muted, min(w, h) * 0.12f).apply { textAlign = Paint.Align.CENTER }
        c.drawText(text, w / 2f, h / 2f + tp.textSize / 3, tp)
    }

    /** Small label in capitals, top left. */
    private fun label(c: Canvas, text: String, x: Float, y: Float, size: Float, p: Palette) {
        val lp = paint(p.muted, size).apply { letterSpacing = 0.08f }
        c.drawText(text.uppercase(Locale.getDefault()), x, y, lp)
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
        val wx = s.weather ?: return message(c, w, h, p, "Waiting for weather…")
        background(c, p)
        val pad = min(w, h) * 0.06f
        val wide = w > h * 1.5f
        val r = (if (wide) min(h.toFloat(), w * 0.48f) else min(w, h).toFloat()) / 2f - pad
        val cx = if (wide) pad + r else w / 2f
        val cy = h / 2f
        gauge(c, cx, cy, r, p, wx.windSpeedKmh, s.rel)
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
    /** The second value of a double field: a number and a word, each with its own shorter form for small fields. */
    data class Second(val value: String, val word: String, val shortWord: String = word, val wordColor: Int? = null)

    /**
     * Double field: title top left, the main value big in its colour, and a smaller second value
     * beside it on the same line, right-aligned. When room runs out the main unit goes first,
     * then the shorter title and word, then everything shrinks together.
     */
    fun double(
        c: Canvas, w: Int, h: Int, p: Palette,
        title: String, shortTitle: String,
        value: String, unit: String, color: Int,
        second: Second,
    ) {
        background(c, p)
        val pad = min(w, h) * 0.08f
        val labelSize = (h * 0.13f).coerceIn(MIN_TEXT, 26f)
        val lp = paint(p.muted, labelSize).apply { letterSpacing = 0.08f }
        val fullTitle = title.uppercase(Locale.getDefault())
        val avail = w - 2 * pad
        val shown = if (lp.measureText(fullTitle) <= avail) title else shortTitle
        label(c, shown, pad, pad + labelSize, fit(lp, shown.uppercase(Locale.getDefault()), avail).textSize, p)

        val room = h - 2 * pad - labelSize * 1.3f
        var size = room * 1.3f
        val vp = paint(color, size, light)
        val up = paint(p.muted, 0f)
        val sp = paint(p.muted, 0f, light)
        val wp = paint(second.wordColor ?: p.muted, 0f)
        var u = unit
        var word = second.word
        fun sizes() {
            vp.textSize = size
            up.textSize = (size * 0.28f).coerceAtLeast(MIN_TEXT)
            sp.textSize = (size * 0.46f).coerceAtLeast(MIN_TEXT)
            wp.textSize = (size * 0.28f).coerceAtLeast(MIN_TEXT * 0.85f)
        }
        val gap = pad * 0.35f
        fun needed(): Float {
            val unitW = if (u.isEmpty()) 0f else gap + up.measureText(u)
            val wordW = if (word.isEmpty()) 0f else gap * 0.6f + wp.measureText(word)
            return vp.measureText(value) + unitW + gap * 2 + sp.measureText(second.value) + wordW
        }
        sizes()
        if (needed() > avail) u = ""
        if (needed() > avail) word = second.shortWord
        if (needed() > avail) {
            size *= avail / needed()
            sizes()
        }
        val baseline = h - pad
        c.drawText(value, pad, baseline, vp)
        if (u.isNotEmpty()) c.drawText(u, pad + vp.measureText(value) + gap, baseline, up)
        var x = w - pad
        if (word.isNotEmpty()) {
            wp.textAlign = Paint.Align.RIGHT
            c.drawText(word, x, baseline, wp)
            x -= wp.measureText(word) + gap * 0.6f
        }
        sp.textAlign = Paint.Align.RIGHT
        c.drawText(second.value, x, baseline, sp)
    }

    private fun fit(paint: Paint, text: String, maxW: Float): Paint {
        val wNow = paint.measureText(text)
        if (wNow > maxW && wNow > 0) paint.textSize = (paint.textSize * maxW / wNow).coerceAtLeast(10f)
        return paint
    }

    /** A single number with a label, coloured by headwind/tailwind. The number fills whatever room the field has. */
    fun number(c: Canvas, w: Int, h: Int, p: Palette, title: String, value: String, unit: String, color: Int, sub: String? = null) {
        background(c, p)
        val pad = min(w, h) * 0.08f
        val labelSize = (h * 0.13f).coerceIn(MIN_TEXT, 26f)
        label(c, title, pad, pad + labelSize, labelSize, p)
        if (sub != null) {
            // Small extra line, top right, shrunk to the space the title leaves.
            val titleW = paint(p.muted, labelSize).apply { letterSpacing = 0.08f }.measureText(title.uppercase(Locale.getDefault()))
            val sp = fit(paint(p.muted, labelSize).apply { textAlign = Paint.Align.RIGHT }, sub, w - 3 * pad - titleW)
            c.drawText(sub, w - pad, pad + labelSize, sp)
        }
        val room = h - 2 * pad - labelSize * 1.3f
        var size = room * 1.3f
        val vp = paint(color, size, light)
        val up = paint(p.muted, (size * 0.28f).coerceAtLeast(MIN_TEXT))
        val gap = pad * 0.4f
        val needed = vp.measureText(value) + gap + up.measureText(unit)
        if (needed > w - 2 * pad) {
            size *= (w - 2 * pad) / needed
            vp.textSize = size
            up.textSize = (size * 0.28f).coerceAtLeast(MIN_TEXT)
        }
        val baseline = h - pad
        c.drawText(value, pad, baseline, vp)
        c.drawText(unit, pad + vp.measureText(value) + gap, baseline, up)
    }

    /** Rain in the next 2 hours: pill bars that get darker as the rain gets heavier, with clock times below. */
    fun rain(c: Canvas, w: Int, h: Int, p: Palette, s: FieldState) {
        val wx = s.weather ?: return message(c, w, h, p, "Waiting…")
        background(c, p)
        // Narrow fields (half the screen width or less) drop the title and show fewer times.
        val compact = w < 320
        val pad = min(w, h) * 0.07f
        val textSize = (h * 0.09f).coerceIn(MIN_TEXT, 26f)
        val mins = wx.minutesUntilRain(s.nowSec)
        val (lead, value) = when {
            mins == null -> "Dry for " to "2 h"
            mins == 0 -> "" to "Raining now"
            else -> (if (compact) "Rain in " else "Starts in ") to "$mins min"
        }
        val top = pad + textSize
        val vp = paint(soonColor(p, mins), textSize)
        val hp = paint(p.text, textSize)
        if (compact) {
            c.drawText(lead, pad, top, hp)
            c.drawText(value, pad + hp.measureText(lead), top, vp)
        } else {
            label(c, "Rain · next 2 h", pad, top, textSize * 0.85f, p)
            vp.textAlign = Paint.Align.RIGHT
            hp.textAlign = Paint.Align.RIGHT
            c.drawText(value, w - pad, top, vp)
            c.drawText(lead, w - pad - vp.measureText(value), top, hp)
        }

        val timeSize = (h * 0.075f).coerceIn(MIN_TEXT * 0.9f, 22f)
        val chartTop = top + textSize * 0.9f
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
