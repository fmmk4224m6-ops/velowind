package com.velowind.ride

import com.velowind.weather.Weather
import java.util.Locale

/** Plain helpers for the double fields, kept free of Android so they can be tested. */
object Pairs {
    enum class Daylight { GOOD, CLOSE, DARK }

    /**
     * How the daylight looks. With a route: green if you arrive more than 30 min before sunset,
     * orange within 30 min, red after dark. Without one: green with an hour or more left, orange under an hour.
     */
    fun daylight(sunsetSec: Long, etaSec: Long?, nowSec: Long): Daylight {
        if (nowSec >= sunsetSec) return Daylight.DARK
        if (etaSec != null) {
            val margin = sunsetSec - etaSec
            return when {
                margin > 30 * 60 -> Daylight.GOOD
                margin > 0 -> Daylight.CLOSE
                else -> Daylight.DARK
            }
        }
        return if (sunsetSec - nowSec >= 3600) Daylight.GOOD else Daylight.CLOSE
    }

    /** Hours and minutes, e.g. 1:52. */
    fun hm(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return "%d:%02d".format(Locale.ROOT, s / 3600, (s % 3600) / 60)
    }

    /** Rain expected from now to the end of the 2-hour forecast, mm. */
    fun rainAheadMm(weather: Weather, nowSec: Long): Double =
        weather.rain.filter { it.time + 15 * 60 > nowSec }.sumOf { it.mm }

    /** mm with one decimal under 10, whole above. */
    fun mm(v: Double): String = if (v < 9.95) "%.1f".format(Locale.getDefault(), v) else Math.round(v).toString()

    fun km(m: Double): String = "%.1f".format(Locale.getDefault(), m / 1000)
}
