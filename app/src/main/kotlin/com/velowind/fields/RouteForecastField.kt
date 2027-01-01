package com.velowind.fields

import android.graphics.Canvas
import com.velowind.render.Draw
import com.velowind.render.FieldState
import com.velowind.render.ForecastAge
import com.velowind.render.Icon
import com.velowind.render.Palette
import com.velowind.render.RouteDraw
import com.velowind.route.RouteForecast
import com.velowind.route.RouteRepository
import com.velowind.weather.WeatherRepository

/** Wind and rain along the route you are navigating, for the time you reach each part. Best as a large field. */
class RouteForecastField(ext: String, repo: WeatherRepository, private val route: RouteRepository) :
    BitmapField(ext, "route-forecast", repo) {

    override fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState) {
        if (previewing) return RouteDraw.draw(canvas, w, h, palette, RouteForecast.sample())
        when (route.status()) {
            RouteRepository.Status.NO_ROUTE -> Draw.message(canvas, w, h, palette, "Start a route", Icon.ROUTE_CHART, "Wind ahead")
            RouteRepository.Status.LOADING -> Draw.message(canvas, w, h, palette, "Loading…", Icon.ROUTE_CHART, "Wind ahead")
            RouteRepository.Status.READY -> route.chart(state.nowSec)?.let { chart ->
                val age = route.oldSince(state.nowSec)?.let { ForecastAge(Draw.clock(it, chart.utcOffsetSeconds), false) }
                RouteDraw.draw(canvas, w, h, palette.copy(age = age), chart)
            }
                ?: Draw.message(canvas, w, h, palette, "Loading…", Icon.ROUTE_CHART, "Wind ahead")
        }
    }
}
