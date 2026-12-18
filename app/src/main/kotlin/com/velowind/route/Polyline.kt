package com.velowind.route

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLng(val lat: Double, val lng: Double)

/** A route as a list of points with the distance along the route at each point. */
class RouteLine(val points: List<LatLng>) {
    /** Distance from the start to each point, metres. */
    val cumulative: DoubleArray = DoubleArray(points.size).also { d ->
        for (i in 1 until points.size) d[i] = d[i - 1] + Geo.distanceM(points[i - 1], points[i])
    }
    val lengthM: Double get() = if (cumulative.isEmpty()) 0.0 else cumulative.last()

    /** The point [distM] metres along the route, and the direction of travel there (degrees, 0 = north). */
    fun at(distM: Double): Pair<LatLng, Double> {
        if (points.size < 2) return (points.firstOrNull() ?: LatLng(0.0, 0.0)) to 0.0
        val d = distM.coerceIn(0.0, lengthM)
        var i = cumulative.indexOfFirst { it >= d }.coerceAtLeast(1)
        // Skip zero-length segments so the bearing is defined.
        while (i < points.size - 1 && cumulative[i] == cumulative[i - 1]) i++
        val a = points[i - 1]
        val b = points[i]
        val seg = cumulative[i] - cumulative[i - 1]
        val f = if (seg > 0) (d - cumulative[i - 1]) / seg else 0.0
        return LatLng(a.lat + (b.lat - a.lat) * f, a.lng + (b.lng - a.lng) * f) to Geo.bearing(a, b)
    }
}

object Polyline {
    /** Decodes a Google encoded polyline. The Karoo uses precision 5. */
    fun decode(encoded: String, precision: Int = 5): List<LatLng> {
        val factor = Math.pow(10.0, precision.toDouble())
        val out = ArrayList<LatLng>()
        var index = 0
        var lat = 0L
        var lng = 0L
        while (index < encoded.length) {
            for (k in 0..1) {
                var result = 0L
                var shift = 0
                var b: Int
                do {
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f).toLong() shl shift)
                    shift += 5
                } while (b >= 0x20 && index < encoded.length)
                val delta = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
                if (k == 0) lat += delta else lng += delta
            }
            out.add(LatLng(lat / factor, lng / factor))
        }
        return out
    }
}

object Geo {
    private const val R = 6_371_000.0

    fun distanceM(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * R * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Direction from [a] to [b], degrees clockwise from north. */
    fun bearing(a: LatLng, b: LatLng): Double {
        val la = Math.toRadians(a.lat)
        val lb = Math.toRadians(b.lat)
        val dl = Math.toRadians(b.lng - a.lng)
        val y = sin(dl) * cos(lb)
        val x = cos(la) * sin(lb) - sin(la) * cos(lb) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }
}
