package com.velowind.route

import org.junit.Assert.assertEquals
import org.junit.Test

class RouteTest {
    @Test
    fun decodesGoogleExample() {
        val pts = Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, pts.size)
        assertEquals(38.5, pts[0].lat, 1e-5)
        assertEquals(-120.2, pts[0].lng, 1e-5)
        assertEquals(40.7, pts[1].lat, 1e-5)
        assertEquals(-120.95, pts[1].lng, 1e-5)
        assertEquals(43.252, pts[2].lat, 1e-5)
        assertEquals(-126.453, pts[2].lng, 1e-5)
    }

    @Test
    fun bearingAndPointsAlongRoute() {
        // About 11 km due north, then about 11 km due east (at the equator).
        val line = RouteLine(listOf(LatLng(0.0, 0.0), LatLng(0.1, 0.0), LatLng(0.1, 0.1)))
        assertEquals(22_239.0, line.lengthM, 50.0)
        val (_, northBearing) = line.at(5_000.0)
        assertEquals(0.0, northBearing, 0.5)
        val (_, eastBearing) = line.at(15_000.0)
        assertEquals(90.0, eastBearing, 0.5)
        val pts = RouteForecast.samplePoints(line)
        assertEquals(RouteForecast.POINTS, pts.size)
        assertEquals(line.lengthM, pts.last().distM, 0.001)
    }

    @Test
    fun chartUsesForecastForArrivalTime() {
        val line = RouteLine(listOf(LatLng(0.0, 0.0), LatLng(0.1, 0.0)))
        val pts = RouteForecast.samplePoints(line, 2)
        val now = 1_000_000L
        // Hour 0: wind from the north (headwind riding north). Hour 1: wind from the south (tailwind).
        val fc = PointForecast(0, longArrayOf(now, now + 3600), doubleArrayOf(20.0, 20.0), doubleArrayOf(0.0, 180.0), doubleArrayOf(0.0, 2.0))
        // 11 km at 2 m/s takes over an hour, so the end point uses hour 1.
        val chart = RouteForecast.chart(pts, listOf(fc, fc), line.lengthM, 0.0, 2.0, now)
        assertEquals(13.0, chart.headwindKmh[0], 0.01)
        assertEquals(-13.0, chart.headwindKmh[1], 0.01)
        assertEquals(2.0, chart.rainMm[1], 0.001)
    }

    @Test
    fun parsesSeveralPlaces() {
        val one = """{"hourly":{"time":[1,2],"wind_speed_10m":[5,6],"wind_direction_10m":[90,null],"precipitation":[0,0.4]}}"""
        val many = RouteForecast.parse("[$one,$one]")
        assertEquals(2, many.size)
        assertEquals(0.4, many[1].rainMm[1], 1e-9)
        assertEquals(1, RouteForecast.parse(one).size)
    }

    @Test
    fun aheadStartsWhereYouAre() {
        val c = RouteChart(
            lengthM = 3000.0, progressM = 1500.0, distM = listOf(0.0, 1000.0, 2000.0, 3000.0), headwindKmh = listOf(0.0, 10.0, 20.0, 30.0),
            rainMm = listOf(0.0, 0.0, 1.0, 2.0), cross = listOf(false, false, true, false), etaSec = listOf(50, 50, 60, 70),
        ).ahead()
        assertEquals(1500.0, c.lengthM, 1e-9)
        assertEquals(listOf(0.0, 500.0, 1500.0), c.distM)
        assertEquals(listOf(15.0, 20.0, 30.0), c.headwindKmh)
        assertEquals(listOf(0.5, 1.0, 2.0), c.rainMm)
        assertEquals(listOf(true, true, false), c.cross)
        assertEquals(listOf(50L, 60L, 70L), c.etaSec)
    }

    @Test
    fun aheadKeepsTheWholeRouteAtTheStartAndSurvivesTheFinish() {
        val c = RouteForecast.sample(0)
        assertEquals(16, c.copy(progressM = 0.0).ahead().distM.size)
        assertEquals(0.0, c.copy(progressM = c.lengthM).ahead().lengthM, 1e-9)
    }
}
