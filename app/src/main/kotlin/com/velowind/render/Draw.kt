package com.velowind.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.velowind.weather.RelativeWind
import com.velowind.weather.Weather
import com.velowind.ride.Pairs
import com.velowind.weather.WindKind
import com.velowind.weather.WindMath
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Everything a field needs to draw itself. [rel] is null while there is no GPS heading (e.g. standing still). */
data class FieldState(
    val weather: Weather?, val rel: RelativeWind?, val nowSec: Long, val preview: Boolean = false,
    /** The last forecast after it expired, when [weather] is null. Only sunset may still be read from it. */
    val expired: Weather? = null,
) {
    /** The weather to read sunset from: it stays right all day. */
    val sun: Weather? get() = weather ?: expired?.takeIf { w -> w.sunset?.let { nowSec < it + 3600 } == true }

    /** The weather for rain fields: null when it does not reach 2 hours ahead. */
    val rain: Weather? get() = weather?.takeIf { it.knowsRain(nowSec) }

    /** What the fields should say about the forecast's age, null when it is fresh. */
    val age: ForecastAge?
        get() = when {
            expired != null -> ForecastAge(Draw.clock(expired.fetchedAt / 1000, expired.utcOffsetSeconds), true)
            weather != null && weather.isOld(nowSec) -> ForecastAge(Draw.clock(weather.fetchedAt / 1000, weather.utcOffsetSeconds), false)
            else -> null
        }

    companion object {
        /** Puts the forecast in [FieldState.weather], or in [FieldState.expired] once it is too old to show. */
        fun of(weather: Weather?, heading: Double?, nowSec: Long): FieldState {
            if (weather != null && weather.isExpired(nowSec)) return FieldState(null, null, nowSec, expired = weather)
            val rel = if (weather != null && heading != null) WindMath.relative(weather.windSpeedKmh, weather.windFromDeg, heading) else null
            return FieldState(weather, rel, nowSec)
        }
    }
}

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
        WindKind.CROSS -> p.cross
        null -> p.muted
    }

    /** Minutes-until-rain colour: red under 15 min, orange under 30, green otherwise. */
    fun soonColor(p: Palette, minutes: Int?) = when {
        minutes == null -> p.green
        minutes < 15 -> p.red
        minutes < 30 -> p.orange
        else -> p.green
    }

    /** Clock time (HH:mm) at the forecast location. Formatters are made once per thread and offset. */
    fun clock(epochSec: Long, utcOffsetSeconds: Int): String =
        formatters.get()!!.getOrPut(utcOffsetSeconds) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).apply { timeZone = SimpleTimeZone(utcOffsetSeconds * 1000, "forecast") }
        }.format(Date(epochSec * 1000))

    private val formatters = ThreadLocal.withInitial { HashMap<Int, SimpleDateFormat>() }

    fun background(c: Canvas, p: Palette) = c.drawColor(p.bg)

    /**
     * A short note in place of the value ("Start a route"), under the field's header when it has one.
     * While waiting for weather or a heading, a dimmed "--" stands in the number's place, like the
     * Karoo shows without a sensor.
     */
    fun message(c: Canvas, w: Int, h: Int, p: Palette, text: String, icon: Icon? = null, title: String? = null) {
        background(c, p)
        if (title != null && (text == WAITING || text == NO_HEADING)) {
            val hd = header(c, w, h, p, icon, title)
            val room = h - hd.bottom - hd.pad * 0.3f
            if (text == WAITING && p.age?.expired == true) {
                val ns = hd.titleSize * 0.8f
                val np = paint(p.orange, ns)
                val note = listOf("No forecast since ${p.age.time}", "No data since ${p.age.time}", "Since ${p.age.time}", p.age.time).let { l -> l.firstOrNull { np.measureText(it) <= w - 2 * hd.pad } ?: l.last() }
                c.drawText(note, hd.pad, hd.bottom + hd.pad * 0.3f + ns * 0.8f, np)
            }
            val dp = paint(p.muted, (room * 1.0f).coerceAtLeast(MIN_TEXT), Fonts.value).apply { textAlign = Paint.Align.RIGHT }
            c.drawText("--", w - hd.pad, h - hd.pad * 0.55f, dp)
            return
        }
        val top = if (title != null) header(c, w, h, p, icon, title).bottom else 0f
        val tp = fit(paint(p.muted, min(w, h) * 0.12f, light).apply { textAlign = Paint.Align.CENTER }, text, w * 0.9f)
        c.drawText(text, w / 2f, (top + h) / 2f + tp.textSize / 3, tp)
    }


    /**
     * The wind around you, seen from above: you are the chevron in the middle, riding up. The arrow
     * is the wind blowing across you, from the dot (where it comes from) to where it goes, in the
     * colour of what it does to you: orange headwind, green tailwind, white (black by day) crosswind.
     */
    fun ring(c: Canvas, cx: Float, cy: Float, r: Float, p: Palette, rel: RelativeWind?) {
        c.drawCircle(cx, cy, r, paint(p.line).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(1.5f, r * 0.025f) })
        val tp = paint(p.tick).apply { strokeCap = Paint.Cap.ROUND }
        val ro = r * 0.97f
        for (i in 0 until 16) {
            val a = Math.toRadians(i * 22.5)
            val major = i % 4 == 0
            val len = r * if (major) 0.14f else 0.07f
            tp.color = if (major) p.tickMajor else p.tick
            tp.strokeWidth = r * if (major) 0.03f else 0.02f
            val s = sin(a).toFloat(); val k = cos(a).toFloat()
            c.drawLine(cx + ro * s, cy - ro * k, cx + (ro - len) * s, cy - (ro - len) * k, tp)
        }
        if (rel != null) {
            val col = kindColor(p, rel.kind)
            val a = Math.toRadians(rel.relativeAngle)
            val dx = -sin(a).toFloat(); val dy = cos(a).toFloat() // the way the wind blows
            val nx = -dy; val ny = dx
            val sx = cx - dx * r * 0.80f; val sy = cy - dy * r * 0.80f
            val tx = cx + dx * r * 0.86f; val ty = cy + dy * r * 0.86f
            val bx = tx - dx * r * 0.26f; val by = ty - dy * r * 0.26f
            val hw = r * 0.16f
            c.drawLine(sx, sy, bx + dx * 2, by + dy * 2, paint(col).apply { strokeWidth = r * 0.085f; strokeCap = Paint.Cap.ROUND })
            val head = Path().apply { moveTo(tx, ty); lineTo(bx + nx * hw, by + ny * hw); lineTo(bx - nx * hw, by - ny * hw); close() }
            c.drawPath(head, paint(col).apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = r * 0.03f; strokeJoin = Paint.Join.ROUND })
            c.drawCircle(sx, sy, r * 0.1f, paint(col))
        }
        // You.
        val b = r * 0.24f
        c.drawCircle(cx, cy, b * 1.15f, paint(p.bg))
        val you = Path().apply {
            moveTo(cx, cy - b); lineTo(cx + b * 0.78f, cy + b * 0.85f); lineTo(cx, cy + b * 0.45f); lineTo(cx - b * 0.78f, cy + b * 0.85f); close()
        }
        c.drawPath(you, paint(p.text).apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = b * 0.12f; strokeJoin = Paint.Join.ROUND })
    }

    /**
     * The wind gauge field: the ring, and one number — the wind that matters to you now (the part
     * against you, behind you or from the side, whichever is strongest), with HEAD, TAIL or CROSS.
     */
    fun windGauge(c: Canvas, w: Int, h: Int, p: Palette, s: FieldState) {
        s.weather ?: return message(c, w, h, p, WAITING, Icon.WIND, "Wind")
        background(c, p)
        val rel = s.rel
        val col = kindColor(p, rel?.kind)
        val value = rel?.main?.roundToInt()?.toString() ?: "--"
        val vp = paint(if (rel == null) p.muted else col, 10f, Fonts.value).apply { textAlign = Paint.Align.RIGHT }
        val wide = w > h * 1.5f
        if (wide && w < FULL_WIDTH) {
            // Half the screen: the ring on the left, the word and the number on the right.
            val word = rel?.let { kindWord(it.kind) } ?: "WIND"
            val pad = h * 0.06f
            val r = min((h - 2 * pad) / 2, w * 0.27f)
            ring(c, pad + r, h / 2f, r, p, rel)
            val room = w - 3 * pad - 2 * r
            val tp = fit(paint(p.text, 30f).apply { textAlign = Paint.Align.RIGHT }, word, room)
            c.drawText(word, w - pad, pad + tp.textSize * 0.82f, tp)
            p.age?.let {
                val ap = fit(paint(p.orange, 22f, Fonts.label).apply { textAlign = Paint.Align.RIGHT }, it.time, room)
                c.drawText(it.time, w - pad, pad + tp.textSize * 0.82f + ap.textSize * 1.1f, ap)
            }
            vp.textSize = h * 0.72f
            fit(vp, if (value.length < 2) "00" else value, room)
            c.drawText(value, w - pad, h - pad * 1.2f, vp)
            return
        }
        if (wide) {
            val hd = header(c, w, h, p, Icon.WIND, "Wind", iconBeside = true)
            val pad = hd.pad
            val r = (h - pad * 0.6f) / 2 - pad * 0.2f
            val cx = pad + r
            ring(c, cx, h / 2f + pad * 0.1f, r, p, rel)
            val x0 = cx + r + pad * 1.6f
            val ls = maxOf(13f, hd.titleSize * 0.7f)
            if (rel != null) {
                val word = when (rel.kind) { WindKind.HEAD -> "Headwind"; WindKind.TAIL -> "Tailwind"; WindKind.CROSS -> "Crosswind" }
                drawLabel(c, x0, hd.bottom + ls * 2.2f, ls, word.uppercase(Locale.getDefault()), paint(col, ls, Fonts.label).apply { letterSpacing = 0.04f }, rel.relativeAngle)
            }
            vp.textSize = (h - hd.bottom) * 0.8f
            fit(vp, value, w - x0 - pad)
            c.drawText(value, w - pad, h - pad * 0.55f, vp)
            return
        }
        val hd = header(c, w, h, p, Icon.WIND, "Wind")
        val pad = hd.pad
        val room = h - hd.bottom
        val r = min(w * 0.30f, room * 0.40f)
        ring(c, w / 2f, hd.bottom + room * 0.40f, r, p, rel)
        vp.textSize = min(room * 0.34f, w * 0.28f).coerceAtLeast(MIN_TEXT)
        c.drawText(value, w - pad, h - pad * 0.55f, vp)
        if (rel != null) {
            val ls = maxOf(12f, hd.titleSize * 0.66f)
            val word = kindWord(rel.kind)
            drawLabel(c, pad, h - pad * 0.55f - vp.textSize * 0.08f, ls, word, paint(col, ls, Fonts.label).apply { letterSpacing = 0.04f }, rel.relativeAngle)
        }
    }

    private fun kindWord(kind: WindKind) = when (kind) { WindKind.HEAD -> "HEAD"; WindKind.TAIL -> "TAIL"; WindKind.CROSS -> "CROSS" }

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
    fun header(
        c: Canvas, w: Int, h: Int, p: Palette, icon: Icon?, title: String, ink: Int = p.text, iconColor: Int = p.icon,
        iconBeside: Boolean = false,
    ): Header {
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
        val age = p.age
        if (age != null && !age.expired) {
            // An old forecast: an orange clock takes the icon's place, with the time if there is room.
            val ageColor = if (ink == p.text) p.orange else ink // black on a zone colour
            val ap = paint(ageColor, tp.textSize * 0.72f, Fonts.label)
            val free = w - 2 * pad - lines.first().let { tp.measureText(it) } - iconSize - pad * 1.2f
            if (!iconBeside) {
                Icons.draw(c, Icon.CLOCK, pad, pad, iconSize, ageColor)
                if (ap.measureText(age.time) <= free) c.drawText(age.time, pad + iconSize + pad * 0.4f, pad + iconSize * 0.78f, ap)
                return Header(pad, pad + lh * lines.size, tp.textSize)
            }
        }
        if (icon != null) {
            // Beside the title when something else (the wind ring) fills the top left.
            val ix = if (iconBeside) w - pad - widest * tp.textSize / ts - iconSize - pad * 0.5f else pad
            Icons.draw(c, icon, ix, pad, iconSize, iconColor)
        }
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
     * optional second value under the title; in low fields across the whole screen it stands bottom
     * left. Only the field's size decides which, so nothing moves while you ride. [fill] paints the whole field
     * (power zones), with black ink on it. [sizeFor] is the text the number is sized for, so a
     * live value keeps its size when it gains a digit.
     */
    fun number(
        c: Canvas, w: Int, h: Int, p: Palette, icon: Icon?, title: String, value: String, color: Int? = null,
        second: Second? = null, fill: Int? = null, sizeFor: String = value,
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
            val vw = maxOf(vp.measureText(value), vp.measureText(sizeFor))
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
        if (w >= FULL_WIDTH && h < w * 0.5f) {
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

        // One line under the title ("27 GUST"), then the number below it at full width.
        val ls2 = (hd.titleSize * 0.74f).coerceAtLeast(16f)
        val vs2 = (hd.titleSize * 1.35f).coerceAtLeast(20f)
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

    /**
     * Rain in the next 2 hours. The answer comes first and big: "30 min" under RAIN IN (red under 15,
     * orange under 30, green otherwise), "Now" or "Dry", with the total beside it. Bars get darker as
     * the rain gets heavier; the first one is always now.
     */
    fun rain(c: Canvas, w: Int, h: Int, p: Palette, s: FieldState) {
        val wx = s.rain ?: return message(c, w, h, p, WAITING, Icon.RAIN, "Rain")
        background(c, p)
        val mins = wx.minutesUntilRain(s.nowSec)
        val hd = header(c, w, h, p, Icon.RAIN, when (mins) { null -> "Rain 2 h"; 0 -> "Rain"; else -> "Rain in" })
        val pad = hd.pad
        val ns = min((h - hd.bottom) * 0.46f, w * 0.24f).coerceAtLeast(MIN_TEXT)
        val nb = hd.bottom + ns * 0.78f + pad * 0.15f
        val main = when (mins) { null -> "Dry"; 0 -> "Now"; else -> "$mins min" }
        val vp = paint(soonColor(p, mins), ns, Fonts.value).apply { textAlign = Paint.Align.RIGHT }
        fit(vp, main, w - 2 * pad)
        c.drawText(main, w - pad, nb, vp)
        if (mins != null) {
            val total = Pairs.mm(Pairs.rainAheadMm(wx, s.nowSec)) + " mm"
            val sp = paint(p.text, (ns * 0.5f).coerceAtLeast(18f), Fonts.value)
            if (sp.measureText(total) + vp.measureText(main) + 3 * pad <= w) c.drawText(total, pad, nb, sp)
        }

        val timeSize = (h * 0.1f).coerceIn(16f, 24f)
        val chartTop = nb + pad * 0.9f
        val chartBottom = h - pad - timeSize * 1.3f
        val chartH = chartBottom - chartTop
        val slots = wx.rainAhead(s.nowSec)
        if (slots.isEmpty() || chartH <= 0) return
        val gap = w * 0.018f
        val barW = (w - 2 * pad - gap * (slots.size - 1)) / slots.size
        val bar = paint(p.line)
        slots.forEachIndexed { i, slot ->
            val dry = slot.mm < Weather.RAIN_THRESHOLD_MM
            val f = (slot.mm / HEAVY_MM).toFloat().coerceIn(0f, 1f)
            val bh = if (dry) min(barW * 0.4f, chartH * 0.15f) else maxOf(min(barW, chartH * 0.3f), chartH * (0.15f + 0.85f * f))
            bar.color = if (dry) p.tick else Palette.mix(p.rainLight, p.rainHeavy, 0.25f + 0.75f * f)
            val x = pad + i * (barW + gap)
            val r = min(barW / 2, bh / 2)
            c.drawRoundRect(RectF(x, chartBottom - bh, x + barW, chartBottom), r, r, bar)
        }
        // "now", then clock times under the middle and the end.
        val n = slots.size
        for (i in listOf(0, n / 2, n)) {
            val t = if (i < n) slots[i].time else slots.last().time + 900
            val tp = if (i == 0) paint(p.text, timeSize, Fonts.label) else paint(p.muted, timeSize)
            tp.textAlign = when (i) { 0 -> Paint.Align.LEFT; n -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
            val x = if (i == n) w - pad else pad + i * (barW + gap) - if (i == 0) 0f else gap / 2
            c.drawText(if (i == 0) "now" else clock(t, wx.utcOffsetSeconds), x, h - pad * 0.8f, tp)
        }
    }

    /** 2 mm in 15 minutes is drawn as the darkest blue. */
    private const val HEAVY_MM = 2.0

    /** Smallest text drawn, in pixels, so small fields stay readable. */
    private const val MIN_TEXT = 14f
    const val WAITING = "Waiting…"
    const val NO_HEADING = "No heading"
    /** From this width (in pixels) a field spans the Karoo's screen. */
    private const val FULL_WIDTH = 400
}
