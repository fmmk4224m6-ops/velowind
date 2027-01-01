package com.velowind.fields

import android.graphics.Canvas
import com.velowind.render.Draw
import com.velowind.render.Draw.Second
import com.velowind.render.FieldState
import com.velowind.render.Icon
import com.velowind.render.Palette
import com.velowind.ride.Pairs
import com.velowind.ride.RideValues
import com.velowind.weather.RelativeWind
import com.velowind.weather.WeatherRepository
import com.velowind.weather.WindKind
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Double fields: two values that belong together in one field. The main value is big and in its
 * colour; the second one is smaller, under the title.
 */
abstract class DoubleField(ext: String, typeId: String, repo: WeatherRepository, protected val ride: RideValues) :
    BitmapField(ext, typeId, repo) {

    // Sample ride values for the Karoo's page editor.
    protected val speedMs get() = if (previewing) 31.4 / 3.6 else ride.speedMs
    protected val powerW get() = if (previewing) 238.0 else ride.powerW
    protected val toDestM get() = if (previewing) 18_400.0 else ride.distanceToDestinationM
    protected fun eta(nowSec: Long) = if (previewing) nowSec + 48 * 60 else ride.etaSec(nowSec)

    protected fun offset(state: FieldState) =
        state.sun?.utcOffsetSeconds ?: (TimeZone.getDefault().getOffset(state.nowSec * 1000) / 1000)

    /** The wind beside a ride value: "12 head" in orange or "8 tail" in green. */
    protected fun windSecond(p: Palette, rel: RelativeWind?): Second {
        if (rel == null) return Second("–", "wind")
        val word = kindWord(rel.kind)
        return Second(rel.main.roundToInt().toString(), word, word, Draw.kindColor(p, rel.kind), arrowDeg = rel.relativeAngle)
    }

    protected fun kindWord(kind: WindKind) = when (kind) { WindKind.HEAD -> "head"; WindKind.TAIL -> "tail"; WindKind.CROSS -> "cross" }

    protected fun waiting(c: Canvas, w: Int, h: Int, p: Palette, icon: Icon, title: String, text: String = Draw.WAITING) =
        Draw.message(c, w, h, p, text, icon, title)
}

/** Headwind or tailwind now, with the gusts beside it. */
class HeadwindGustField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-headwind-gust", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather ?: return waiting(canvas, w, h, palette, Icon.WIND, "Headwind")
        val rel = state.rel ?: return waiting(canvas, w, h, palette, Icon.WIND, "Headwind", Draw.NO_HEADING)
        val title = HeadwindField.title(rel.kind)
        Draw.number(
            canvas, w, h, palette, Icon.WIND, title,
            rel.main.roundToInt().toString(), Draw.kindColor(palette, rel.kind),
            Second(wx.gustKmh.roundToInt().toString(), "gust"),
        )
    }

    override fun value(state: FieldState) = state.rel?.headwindComponent
}

/** Minutes until rain, with the rain expected in the next 2 hours beside it. */
class RainAmountField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-rain", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.rain ?: return waiting(canvas, w, h, palette, Icon.RAIN, "Next rain")
        val mins = wx.minutesUntilRain(state.nowSec)
        val main = when (mins) { null -> "Dry"; 0 -> "Now"; else -> mins.toString() }
        Draw.number(
            canvas, w, h, palette, Icon.RAIN, "Next rain",
            main, Draw.soonColor(palette, mins),
            if (mins == null) Second("2 h", "dry for") else Second(Pairs.mm(Pairs.rainAheadMm(wx, state.nowSec)), "mm"),
        )
    }

    override fun value(state: FieldState) = state.rain?.minutesUntilRain(state.nowSec)?.toDouble()
}

/** Feels-like temperature, with the air temperature beside it. */
class FeelsAirField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-feels-air", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather
        val feels = wx?.feelsLikeC?.takeUnless { it.isNaN() } ?: return waiting(canvas, w, h, palette, Icon.TEMP, "Feels like")
        val air = wx.temperatureC.takeUnless { it.isNaN() }?.let { "${it.roundToInt()}°" } ?: "–"
        Draw.number(canvas, w, h, palette, Icon.TEMP, "Feels like", "${feels.roundToInt()}°", null, Second(air, "air"))
    }

    override fun value(state: FieldState) = state.weather?.feelsLikeC?.takeUnless { it.isNaN() }
}

private fun daylightColor(p: Palette, d: Pairs.Daylight) = when (d) {
    Pairs.Daylight.GOOD -> p.green
    Pairs.Daylight.CLOSE -> p.orange
    Pairs.Daylight.DARK -> p.red
}

/** Daylight left, with your arrival time beside it (or the sunset time without a route). */
class DaylightEtaField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-daylight-eta", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.sun
        val sunset = wx?.sunset ?: return waiting(canvas, w, h, palette, Icon.SUN, "Daylight left")
        val eta = eta(state.nowSec)
        val color = daylightColor(palette, Pairs.daylight(sunset, eta, state.nowSec))
        val second = if (eta != null) Second(Draw.clock(eta, offset(state)), "ETA")
        else Second(Draw.clock(sunset, offset(state)), "sunset", "sun")
        Draw.number(canvas, w, h, palette.copy(age = null), Icon.SUN, "Daylight left", Pairs.hm(sunset - state.nowSec), color, second)
    }

    override fun value(state: FieldState) = state.sun?.sunset?.let { ((it - state.nowSec) / 60).coerceAtLeast(0).toDouble() }
}

/** Your speed, with the head or tailwind beside it. */
class SpeedWindField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-speed-wind", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val v = speedMs?.let { "%.1f".format(Locale.getDefault(), it * 3.6) } ?: "–"
        Draw.number(canvas, w, h, palette, Icon.SPEED, "Speed", v, null, windSecond(palette, state.rel), sizeFor = "00.0")
    }

    override fun value(state: FieldState) = speedMs?.let { it * 3.6 }
}

/** Your power, with the head or tailwind beside it. */
class PowerWindField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-power-wind", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val v = powerW?.roundToInt()?.toString() ?: "–"
        Draw.number(canvas, w, h, palette, Icon.POWER, "Power", v, null, windSecond(palette, state.rel), sizeFor = "000")
    }

    override fun value(state: FieldState) = powerW
}

/** Distance to the finish, with the minutes until rain beside it. */
class DestinationRainField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-dest-rain", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val dist = toDestM ?: return waiting(canvas, w, h, palette, Icon.ROUTE, "Dist remain", "Start a route")
        val mins = state.rain?.minutesUntilRain(state.nowSec)
        val second = when {
            state.rain == null -> Second("–", "rain")
            mins == null -> Second("", "dry", "dry", palette.green)
            mins == 0 -> Second("", "rain now", "rain", palette.red)
            else -> Second(mins.toString(), "rain in", "rain", Draw.soonColor(palette, mins))
        }
        Draw.number(canvas, w, h, palette, Icon.ROUTE, "Dist remain", Pairs.km(dist), null, second)
    }

    override fun value(state: FieldState) = toDestM?.let { it / 1000 }
}

/** Your arrival time, with the sunset beside it. */
class EtaSunsetField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-eta-sunset", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val eta = eta(state.nowSec) ?: return waiting(canvas, w, h, palette, Icon.CLOCK, "ETA", "Start a route")
        val sunset = state.sun?.sunset
        val second = if (sunset != null) Second(Draw.clock(sunset, offset(state)), "sunset", "sun") else Second("–", "sun")
        Draw.number(canvas, w, h, palette.copy(age = null), Icon.CLOCK, "ETA", Draw.clock(eta, offset(state)), null, second)
    }

    override fun value(state: FieldState) = eta(state.nowSec)?.let { ((it - state.nowSec) / 60).toDouble() }
}

/**
 * 3-second power on a background in your power zone colour (zones from your Karoo rider profile),
 * with the headwind or tailwind in a dark pill beside it, readable on every zone colour.
 */
class PowerZoneField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "power-zone-wind", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val watts = if (previewing) 252.0 else ride.power3sW
        val zones = if (previewing) Pairs.sampleZones else ride.powerZones
        val zone = watts?.let { Pairs.zoneIndex(it, zones) }
        val fill = zone?.let { Palette.ZONES[it.coerceAtMost(Palette.ZONES.lastIndex)] }
        val rel = state.rel
        val wind = rel?.let {
            val word = kindWord(it.kind)
            Second(it.main.roundToInt().toString(), word, word, Draw.kindColor(if (fill != null) Palette.NIGHT else palette, it.kind), pill = fill != null, arrowDeg = it.relativeAngle)
        } ?: windSecond(palette, null)
        Draw.number(canvas, w, h, palette, Icon.POWER, "3s power", watts?.roundToInt()?.toString() ?: "–", null, wind, fill, sizeFor = "000")
    }

    override fun value(state: FieldState) = ride.power3sW
}
