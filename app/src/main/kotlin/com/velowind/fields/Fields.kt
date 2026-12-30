package com.velowind.fields

import android.graphics.Canvas
import com.velowind.render.Draw
import com.velowind.render.FieldState
import com.velowind.render.Icon
import com.velowind.render.Palette
import com.velowind.weather.WeatherRepository
import com.velowind.weather.WindKind
import kotlin.math.roundToInt

/** Wind gauge: you in the middle, the wind blowing across you, and the one wind number that matters. */
class WindGaugeField(ext: String, repo: WeatherRepository) : BitmapField(ext, "wind-gauge", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) =
        Draw.windGauge(canvas, w, h, palette, state)

    override fun value(state: FieldState) = state.rel?.main
}

/** Single number: how much of the wind is against you, behind you or from the side, whichever is strongest. */
class HeadwindField(ext: String, repo: WeatherRepository) : BitmapField(ext, "headwind", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val rel = state.rel ?: return Draw.message(canvas, w, h, palette, Draw.WAITING, Icon.WIND, "Headwind")
        Draw.number(canvas, w, h, palette, Icon.WIND, title(rel.kind), rel.main.roundToInt().toString(), Draw.kindColor(palette, rel.kind))
    }

    override fun value(state: FieldState) = state.rel?.headwindComponent

    companion object {
        fun title(kind: WindKind) = when (kind) { WindKind.HEAD -> "Headwind"; WindKind.TAIL -> "Tailwind"; WindKind.CROSS -> "Crosswind" }
    }
}

/** Single number: wind speed, coloured orange for headwind and green for tailwind. */
class WindSpeedField(ext: String, repo: WeatherRepository) : BitmapField(ext, "wind-speed", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        val wx = state.weather ?: return Draw.message(canvas, w, h, palette, Draw.WAITING, Icon.WIND, "Wind speed")
        val color = state.rel?.let { Draw.kindColor(palette, it.kind) }
        Draw.number(canvas, w, h, palette, Icon.WIND, "Wind speed", wx.windSpeedKmh.roundToInt().toString(), color)
    }

    override fun value(state: FieldState) = state.weather?.windSpeedKmh
}

/** Rain in the next 2 hours, with clock times and a coloured countdown. */
class RainField(ext: String, repo: WeatherRepository) : BitmapField(ext, "rain", repo) {
    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) =
        Draw.rain(canvas, w, h, palette, state)

    override fun value(state: FieldState) = state.weather?.minutesUntilRain(state.nowSec)?.toDouble()
}
