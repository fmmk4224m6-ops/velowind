package com.velowind.fields

import android.graphics.Canvas
import com.velowind.render.Draw
import com.velowind.render.Draw.Second
import com.velowind.render.FieldState
import com.velowind.render.Icon
import com.velowind.render.Palette
import com.velowind.ride.Pairs
import com.velowind.weather.WeatherRepository
import kotlin.math.roundToInt

/** Sunset time, with the daylight left beside it. Orange when less than an hour of light is left. */
class SunsetField(ext: String, repo: WeatherRepository) : BitmapField(ext, "sunset", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.sun
        val sunset = wx?.sunset ?: return Draw.message(canvas, w, h, palette, Draw.WAITING, Icon.SUN, "Sunset")
        val left = sunset - state.nowSec
        val second = if (left <= 0) Second("", "dark", "dark", palette.orange) else Second(Pairs.hm(left), "left")
        val color = if (left in 1L until 3600L) palette.orange else null
        // Sunset stays right all day, so the forecast's age says nothing here.
        Draw.number(canvas, w, h, palette.copy(age = null), Icon.SUN, "Sunset", Draw.clock(sunset, wx.utcOffsetSeconds), color, second)
    }

    /** Minutes of daylight left. */
    override fun value(state: FieldState) = state.sun?.sunset?.let { ((it - state.nowSec) / 60).coerceAtLeast(0).toDouble() }
}

/** UV index: green 0–2, orange 3–5, red 6 and above. */
class UvField(ext: String, repo: WeatherRepository) : BitmapField(ext, "uv", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val uv = state.weather?.uvIndex?.takeUnless { it.isNaN() } ?: return Draw.message(canvas, w, h, palette, Draw.WAITING, Icon.SUN, "UV")
        val v = uv.roundToInt()
        val (word, color) = when {
            v <= 2 -> "low" to palette.green
            v <= 5 -> "moderate" to palette.orange
            v <= 7 -> "high" to palette.red
            else -> "very high" to palette.red
        }
        Draw.number(canvas, w, h, palette, Icon.SUN, "UV", v.toString(), color, Second("", word, word.substringAfter(' '), color))
    }

    override fun value(state: FieldState) = state.weather?.uvIndex?.takeUnless { it.isNaN() }
}

/** European air quality index: green up to 40 (good/fair), orange up to 80, red above. */
class AirQualityField(ext: String, repo: WeatherRepository) : BitmapField(ext, "air-quality", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val aqi = state.weather?.aqi ?: return Draw.message(canvas, w, h, palette, Draw.WAITING, Icon.AIR, "Air quality")
        val (word, color) = when {
            aqi <= 20 -> "good" to palette.green
            aqi <= 40 -> "fair" to palette.green
            aqi <= 60 -> "moderate" to palette.orange
            aqi <= 80 -> "poor" to palette.orange
            else -> "very poor" to palette.red
        }
        Draw.number(canvas, w, h, palette, Icon.AIR, "Air quality", aqi.toString(), color, Second("", word, word.substringAfter(' '), color))
    }

    override fun value(state: FieldState) = state.weather?.aqi?.toDouble()
}

/** Feels-like temperature (wind chill and humidity included), with the air temperature beside it. */
class FeelsLikeField(ext: String, repo: WeatherRepository) : BitmapField(ext, "feels-like", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather
        val feels = wx?.feelsLikeC?.takeUnless { it.isNaN() } ?: return Draw.message(canvas, w, h, palette, Draw.WAITING, Icon.TEMP, "Feels like")
        val air = wx.temperatureC.takeUnless { it.isNaN() }?.let { Second("${it.roundToInt()}°", "air") }
        Draw.number(canvas, w, h, palette, Icon.TEMP, "Feels like", "${feels.roundToInt()}°", null, air)
    }

    override fun value(state: FieldState) = state.weather?.feelsLikeC?.takeUnless { it.isNaN() }
}

class HumidityField(ext: String, repo: WeatherRepository) : BitmapField(ext, "humidity", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val hum = state.weather?.humidityPct?.takeUnless { it.isNaN() } ?: return Draw.message(canvas, w, h, palette, Draw.WAITING, Icon.RAIN, "Humidity")
        Draw.number(canvas, w, h, palette, Icon.RAIN, "Humidity", "${hum.roundToInt()}%")
    }

    override fun value(state: FieldState) = state.weather?.humidityPct?.takeUnless { it.isNaN() }
}

/** Minutes until rain: red under 15, orange under 30, green otherwise. The clock time it starts sits beside it. */
class NextRainField(ext: String, repo: WeatherRepository) : BitmapField(ext, "next-rain", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.rain ?: return Draw.message(canvas, w, h, palette, Draw.WAITING, Icon.RAIN, "Next rain")
        val mins = wx.minutesUntilRain(state.nowSec)
        val color = Draw.soonColor(palette, mins)
        when (mins) {
            null -> Draw.number(canvas, w, h, palette, Icon.RAIN, "Next rain", "Dry", color, Second("2 h", "dry for"))
            0 -> Draw.number(canvas, w, h, palette, Icon.RAIN, "Next rain", "Now", color)
            else -> Draw.number(
                canvas, w, h, palette, Icon.RAIN, "Next rain", mins.toString(), color,
                Second(Draw.clock(state.nowSec + mins * 60L, wx.utcOffsetSeconds), "at"),
            )
        }
    }

    override fun value(state: FieldState) = state.rain?.minutesUntilRain(state.nowSec)?.toDouble()
}
