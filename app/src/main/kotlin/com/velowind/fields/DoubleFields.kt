package com.velowind.fields

import android.graphics.Canvas
import com.velowind.render.Draw
import com.velowind.render.Draw.Second
import com.velowind.render.FieldState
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
 * colour; the second one is smaller and grey, beside it on the same line.
 */
abstract class DoubleField(ext: String, typeId: String, repo: WeatherRepository, protected val ride: RideValues) :
    BitmapField(ext, typeId, repo) {

    // Sample ride values for the Karoo's page editor.
    protected val speedMs get() = if (previewing) 31.4 / 3.6 else ride.speedMs
    protected val powerW get() = if (previewing) 238.0 else ride.powerW
    protected val toDestM get() = if (previewing) 18_400.0 else ride.distanceToDestinationM
    protected fun eta(nowSec: Long) = if (previewing) nowSec + 48 * 60 else ride.etaSec(nowSec)

    protected fun offset(state: FieldState) =
        state.weather?.utcOffsetSeconds ?: (TimeZone.getDefault().getOffset(state.nowSec * 1000) / 1000)

    /** The wind beside a ride value: "12 head" in orange or "8 tail" in green. */
    protected fun windSecond(p: Palette, rel: RelativeWind?): Second {
        if (rel == null) return Second("–", "wind")
        val word = if (rel.kind == WindKind.HEAD) "head" else "tail"
        return Second(abs(rel.headwindComponent).roundToInt().toString(), word, word, Draw.kindColor(p, rel.kind))
    }

    protected fun waiting(c: Canvas, w: Int, h: Int, p: Palette, text: String = "Waiting…") = Draw.message(c, w, h, p, text)
}

/** Headwind or tailwind now, with the gusts beside it. */
class HeadwindGustField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-headwind-gust", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather ?: return waiting(canvas, w, h, palette)
        val rel = state.rel ?: return waiting(canvas, w, h, palette, "No heading")
        val title = if (rel.kind == WindKind.HEAD) "Headwind" else "Tailwind"
        Draw.double(
            canvas, w, h, palette, title, title,
            abs(rel.headwindComponent).roundToInt().toString(), "km/h", Draw.kindColor(palette, rel.kind),
            Second(wx.gustKmh.roundToInt().toString(), "gust"),
        )
    }

    override fun value(state: FieldState) = state.rel?.headwindComponent
}

/** Minutes until rain, with the rain expected in the next 2 hours beside it. */
class RainAmountField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-rain", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather ?: return waiting(canvas, w, h, palette)
        val mins = wx.minutesUntilRain(state.nowSec)
        val main = when (mins) { null -> "Dry"; 0 -> "Now"; else -> mins.toString() }
        val unit = if (mins != null && mins > 0) "min" else ""
        Draw.double(
            canvas, w, h, palette, "Next rain", "Rain",
            main, unit, Draw.soonColor(palette, mins),
            if (mins == null) Second("2", "h") else Second(Pairs.mm(Pairs.rainAheadMm(wx, state.nowSec)), "mm"),
        )
    }

    override fun value(state: FieldState) = state.weather?.minutesUntilRain(state.nowSec)?.toDouble()
}

/** Feels-like temperature, with the air temperature beside it. */
class FeelsAirField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-feels-air", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather
        val feels = wx?.feelsLikeC?.takeUnless { it.isNaN() } ?: return waiting(canvas, w, h, palette)
        val air = wx.temperatureC.takeUnless { it.isNaN() }?.let { "${it.roundToInt()}°" } ?: "–"
        Draw.double(canvas, w, h, palette, "Feels like", "Feels", "${feels.roundToInt()}°", "", palette.text, Second(air, "air"))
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
        val wx = state.weather
        val sunset = wx?.sunset ?: return waiting(canvas, w, h, palette)
        val eta = eta(state.nowSec)
        val color = daylightColor(palette, Pairs.daylight(sunset, eta, state.nowSec))
        val second = if (eta != null) Second(Draw.clock(eta, offset(state)), "ETA")
        else Second(Draw.clock(sunset, offset(state)), "sunset", "sun")
        Draw.double(canvas, w, h, palette, "Daylight left", "Daylight", Pairs.hm(sunset - state.nowSec), "", color, second)
    }

    override fun value(state: FieldState) = state.weather?.sunset?.let { ((it - state.nowSec) / 60).coerceAtLeast(0).toDouble() }
}

/** Your speed, with the head or tailwind beside it. */
class SpeedWindField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-speed-wind", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val v = speedMs?.let { "%.1f".format(Locale.getDefault(), it * 3.6) } ?: "–"
        Draw.double(canvas, w, h, palette, "Speed", "Speed", v, "km/h", palette.text, windSecond(palette, state.rel))
    }

    override fun value(state: FieldState) = speedMs?.let { it * 3.6 }
}

/** Your power, with the head or tailwind beside it. */
class PowerWindField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-power-wind", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val v = powerW?.roundToInt()?.toString() ?: "–"
        Draw.double(canvas, w, h, palette, "Power", "Power", v, "W", palette.text, windSecond(palette, state.rel))
    }

    override fun value(state: FieldState) = powerW
}

/** Distance to the finish, with the minutes until rain beside it. */
class DestinationRainField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-dest-rain", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val dist = toDestM ?: return waiting(canvas, w, h, palette, "Start a route")
        val mins = state.weather?.minutesUntilRain(state.nowSec)
        val second = when {
            state.weather == null -> Second("–", "rain")
            mins == null -> Second("", "dry", "dry", palette.green)
            mins == 0 -> Second("", "rain now", "rain", palette.red)
            else -> Second(mins.toString(), "min rain", "rain", Draw.soonColor(palette, mins))
        }
        Draw.double(canvas, w, h, palette, "To destination", "To dest", Pairs.km(dist), "km", palette.text, second)
    }

    override fun value(state: FieldState) = toDestM?.let { it / 1000 }
}

/** Your arrival time, with the sunset beside it. */
class EtaSunsetField(ext: String, repo: WeatherRepository, ride: RideValues) : DoubleField(ext, "dbl-eta-sunset", repo, ride) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val eta = eta(state.nowSec) ?: return waiting(canvas, w, h, palette, "Start a route")
        val sunset = state.weather?.sunset
        val second = if (sunset != null) Second(Draw.clock(sunset, offset(state)), "sunset", "sun") else Second("–", "sun")
        Draw.double(canvas, w, h, palette, "ETA", "ETA", Draw.clock(eta, offset(state)), "", palette.text, second)
    }

    override fun value(state: FieldState) = eta(state.nowSec)?.let { ((it - state.nowSec) / 60).toDouble() }
}
