package com.velowind.route

import com.velowind.weather.WindMath
import org.json.JSONArray
import org.json.JSONObject

/** One of the points along the route that the forecast is downloaded for. */
data class RoutePoint(val distM: Double, val pos: LatLng, val bearing: Double)

/** Hourly forecast at one route point. */
class PointForecast(
    val utcOffsetSeconds: Int,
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
    /** True where the wind comes mostly from the side. */
    val cross: List<Boolean> = List(distM.size) { false },
    /** When you get to each point, epoch seconds. */
    val etaSec: List<Long> = emptyList(),
    /** Offset from UTC on the route, for clock times. */
    val utcOffsetSeconds: Int = 0,
) {
    /** Only the road ahead: starts where you are, with distances from there. */
    fun ahead(): RouteChart {
        if (distM.size < 2 || progressM <= 0) return this
        val at = progressM.coerceAtMost(lengthM)
        val i = distM.indexOfLast { it <= at }.coerceIn(0, distM.size - 2)
        val f = ((at - distM[i]) / (distM[i + 1] - distM[i])).coerceIn(0.0, 1.0)
        fun List<Double>.cut() = listOf(this[i] + (this[i + 1] - this[i]) * f) + drop(i + 1)
        return RouteChart(
            lengthM - at, 0.0, distM.cut().map { it - at }, headwindKmh.cut(), rainMm.cut(),
            listOf(cross[if (f < 0.5) i else i + 1]) + cross.drop(i + 1),
            if (etaSec.size == distM.size) etaSec.drop(i) else etaSec, utcOffsetSeconds,
        )
    }
}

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
            PointForecast(o.optInt("utc_offset_seconds", 0), longs("time"), doubles("wind_speed_10m"), doubles("wind_direction_10m"), doubles("precipitation"))
        }
    }

    /**
     * Works out, for each point, when you will get there at [speedMs] and what the wind and rain will be then.
     * Points you have already passed use the current hour.
     */
    fun chart(points: List<RoutePoint>, forecasts: List<PointForecast>, lengthM: Double, progressM: Double, speedMs: Double, nowSec: Long): RouteChart {
        val head = ArrayList<Double>()
        val rain = ArrayList<Double>()
        val cross = ArrayList<Boolean>()
        val etas = ArrayList<Long>()
        points.zip(forecasts).forEach { (pt, fc) ->
            val ahead = (pt.distM - progressM).coerceAtLeast(0.0)
            val eta = nowSec + (ahead / speedMs).toLong()
            val i = fc.hourIndex(eta)
            val rel = WindMath.relative(fc.windKmh[i] * WindMath.BIKE_HEIGHT_FACTOR, fc.windFromDeg[i], pt.bearing)
            head.add(rel.headwindComponent)
            cross.add(WindMath.isCross(rel))
            rain.add(fc.rainMm[i])
            etas.add(eta)
        }
        return RouteChart(
            lengthM, progressM, points.take(head.size).map { it.distM }, head, rain, cross, etas,
            forecasts.firstOrNull()?.utcOffsetSeconds ?: 0,
        )
    }

    /** Sample chart for the field preview in the Karoo's page editor (matches the design). */
    fun sample(nowSec: Long = System.currentTimeMillis() / 1000): RouteChart {
        val wind = listOf(-.55, -.7, -.6, -.35, -.1, .2, -.25, -.5, -.2, .25, .55, .8, .75, .5, .35, .6).map { -it * 20 }
        val rain = listOf(0.0, 0.0, .05, .1, .15, .1, .05, 0.0, 0.0, .1, .35, .75, 1.0, .6, .25, .05).map { it * 3 }
        val len = 84_000.0
        val cross = (0 until 16).map { it in 4..6 }
        val dist = (0 until 16).map { len * it / 15 }
        val etas = dist.map { d -> nowSec + ((d - len / 2).coerceAtLeast(0.0) / (25 / 3.6)).toLong() }
        val offset = java.util.TimeZone.getDefault().getOffset(nowSec * 1000) / 1000
        return RouteChart(len, len / 2, dist, wind, rain, cross, etas, offset)
    }
}
