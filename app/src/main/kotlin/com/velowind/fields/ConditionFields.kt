package com.velowind.fields

import android.graphics.Canvas
import com.velowind.render.Draw
import com.velowind.render.FieldState
import com.velowind.render.Palette
import com.velowind.weather.WeatherRepository
import kotlin.math.roundToInt

/** Sunset time, with the daylight left in the top right. Orange when less than an hour of light is left. */
class SunsetField(ext: String, repo: WeatherRepository) : BitmapField(ext, "sunset", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather
        val sunset = wx?.sunset ?: return Draw.message(canvas, w, h, palette, "Waiting…")
        val left = sunset - state.nowSec
        val sub = if (left <= 0) "after sunset" else "%d h %02d left".format(left / 3600, (left % 3600) / 60)
        val color = if (left in 1L until 3600L) palette.orange else palette.text
        Draw.number(canvas, w, h, palette, "Sunset", Draw.clock(sunset, wx.utcOffsetSeconds), "", color, sub)
    }

    /** Minutes of daylight left. */
    override fun value(state: FieldState) = state.weather?.sunset?.let { ((it - state.nowSec) / 60).coerceAtLeast(0).toDouble() }
}

/** UV index: green 0–2, orange 3–5, red 6 and above. */
class UvField(ext: String, repo: WeatherRepository) : BitmapField(ext, "uv", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val uv = state.weather?.uvIndex?.takeUnless { it.isNaN() } ?: return Draw.message(canvas, w, h, palette, "Waiting…")
        val v = uv.roundToInt()
        val (word, color) = when {
            v <= 2 -> "low" to palette.green
            v <= 5 -> "moderate" to palette.orange
            v <= 7 -> "high" to palette.red
            else -> "very high" to palette.red
        }
        Draw.number(canvas, w, h, palette, "UV index", v.toString(), word, color)
    }

    override fun value(state: FieldState) = state.weather?.uvIndex?.takeUnless { it.isNaN() }
}

/** European air quality index: green up to 40 (good/fair), orange up to 80, red above. */
class AirQualityField(ext: String, repo: WeatherRepository) : BitmapField(ext, "air-quality", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val aqi = state.weather?.aqi ?: return Draw.message(canvas, w, h, palette, "Waiting…")
        val (word, color) = when {
            aqi <= 20 -> "good" to palette.green
            aqi <= 40 -> "fair" to palette.green
            aqi <= 60 -> "moderate" to palette.orange
            aqi <= 80 -> "poor" to palette.orange
            else -> "very poor" to palette.red
        }
        Draw.number(canvas, w, h, palette, "Air quality", aqi.toString(), word, color)
    }

    override fun value(state: FieldState) = state.weather?.aqi?.toDouble()
}

/** Feels-like temperature (wind chill and humidity included), with the air temperature in the top right. */
class FeelsLikeField(ext: String, repo: WeatherRepository) : BitmapField(ext, "feels-like", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather
        val feels = wx?.feelsLikeC?.takeUnless { it.isNaN() } ?: return Draw.message(canvas, w, h, palette, "Waiting…")
        val air = wx.temperatureC.takeUnless { it.isNaN() }?.let { "air ${it.roundToInt()}°" }
        Draw.number(canvas, w, h, palette, "Feels like", "${feels.roundToInt()}°", "", palette.text, air)
    }

    override fun value(state: FieldState) = state.weather?.feelsLikeC?.takeUnless { it.isNaN() }
}

class HumidityField(ext: String, repo: WeatherRepository) : BitmapField(ext, "humidity", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val hum = state.weather?.humidityPct?.takeUnless { it.isNaN() } ?: return Draw.message(canvas, w, h, palette, "Waiting…")
        Draw.number(canvas, w, h, palette, "Humidity", hum.roundToInt().toString(), "%", palette.text)
    }

    override fun value(state: FieldState) = state.weather?.humidityPct?.takeUnless { it.isNaN() }
}

/** Minutes until rain: red under 15, orange under 30, green otherwise. Shows the clock time it starts, top right. */
class NextRainField(ext: String, repo: WeatherRepository) : BitmapField(ext, "next-rain", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather ?: return Draw.message(canvas, w, h, palette, "Waiting…")
        val mins = wx.minutesUntilRain(state.nowSec)
        val color = Draw.soonColor(palette, mins)
        when (mins) {
            null -> Draw.number(canvas, w, h, palette, "Next rain", "Dry", "2 h", color)
            0 -> Draw.number(canvas, w, h, palette, "Next rain", "Now", "", color)
            else -> Draw.number(
                canvas, w, h, palette, "Next rain", mins.toString(), "min", color,
                Draw.clock(state.nowSec + mins * 60L, wx.utcOffsetSeconds),
            )
        }
    }

    override fun value(state: FieldState) = state.weather?.minutesUntilRain(state.nowSec)?.toDouble()
}
