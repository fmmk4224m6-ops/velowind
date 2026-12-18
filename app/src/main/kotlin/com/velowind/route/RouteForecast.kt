package com.velowind.route

import com.velowind.weather.WindMath
import org.json.JSONArray
import org.json.JSONObject

/** One of the points along the route that the forecast is downloaded for. */
data class RoutePoint(val distM: Double, val pos: LatLng, val bearing: Double)

/** Hourly forecast at one route point. */
class PointForecast(
    val times: LongArray,
    val windKmh: DoubleArray,
    val windFromDeg: DoubleArray,
    val rainMm: DoubleArray,
) {
    /** Index of the forecast hour that contains [epochSec]. */
    fun hourIndex(epochSec: Long): Int {
        var i = 0
        while (i < times.size - 1 && times[i + 1] <= epochSec) i++
        return i
    }
}

/** What the route chart draws: values at each route point, for the time you get there. */
data class RouteChart(
    val lengthM: Double,
    val progressM: Double,
    val distM: List<Double>,
    /** Headwind (+) or tailwind (-) in km/h at each point. */
    val headwindKmh: List<Double>,
    /** Rain in mm per hour at each point. */
    val rainMm: List<Double>,
)

object RouteForecast {
    const val POINTS = 16

    fun samplePoints(line: RouteLine, count: Int = POINTS): List<RoutePoint> {
        val len = line.lengthM
        return (0 until count).map { i ->
            val d = len * i / (count - 1)
            val (pos, bearing) = line.at(d)
            RoutePoint(d, pos, bearing)
        }
    }

    fun url(points: List<RoutePoint>): String {
        val lats = points.joinToString(",") { "%.4f".format(java.util.Locale.US, it.pos.lat) }
        val lngs = points.joinToString(",") { "%.4f".format(java.util.Locale.US, it.pos.lng) }
        return "https://api.open-meteo.com/v1/forecast?latitude=$lats&longitude=$lngs" +
            "&hourly=wind_speed_10m,wind_direction_10m,precipitation&forecast_hours=36" +
            "&wind_speed_unit=kmh&timeformat=unixtime&timezone=auto"
    }

    /** Open-Meteo answers with a list for several places (and a single object for one). */
    fun parse(json: String): List<PointForecast> {
        val trimmed = json.trimStart()
        val items = if (trimmed.startsWith("[")) JSONArray(trimmed).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        else listOf(JSONObject(trimmed))
        return items.map { o ->
            val h = o.getJSONObject("hourly")
            fun longs(k: String) = h.getJSONArray(k).let { a -> LongArray(a.length()) { a.getLong(it) } }
            fun doubles(k: String) = h.getJSONArray(k).let { a -> DoubleArray(a.length()) { if (a.isNull(it)) 0.0 else a.getDouble(it) } }
            PointForecast(longs("time"), doubles("wind_speed_10m"), doubles("wind_direction_10m"), doubles("precipitation"))
        }
    }

    /**
     * Works out, for each point, when you will get there at [speedMs] and what the wind and rain will be then.
     * Points you have already passed use the current hour.
     */
    fun chart(points: List<RoutePoint>, forecasts: List<PointForecast>, lengthM: Double, progressM: Double, speedMs: Double, nowSec: Long): RouteChart {
        val head = ArrayList<Double>()
        val rain = ArrayList<Double>()
        points.zip(forecasts).forEach { (pt, fc) ->
            val ahead = (pt.distM - progressM).coerceAtLeast(0.0)
            val eta = nowSec + (ahead / speedMs).toLong()
            val i = fc.hourIndex(eta)
            head.add(WindMath.relative(fc.windKmh[i], fc.windFromDeg[i], pt.bearing).headwindComponent)
            rain.add(fc.rainMm[i])
        }
        return RouteChart(lengthM, progressM, points.take(head.size).map { it.distM }, head, rain)
    }

    /** Sample chart for the field preview in the Karoo's page editor (matches the design). */
    fun sample(): RouteChart {
        val wind = listOf(-.55, -.7, -.6, -.35, -.1, .2, -.25, -.5, -.2, .25, .55, .8, .75, .5, .35, .6).map { -it * 20 }
        val rain = listOf(0.0, 0.0, .05, .1, .15, .1, .05, 0.0, 0.0, .1, .35, .75, 1.0, .6, .25, .05).map { it * 3 }
        val len = 84_000.0
        return RouteChart(len, len / 2, (0 until 16).map { len * it / 15 }, wind, rain)
    }
}
