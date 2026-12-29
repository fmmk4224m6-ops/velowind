package com.velowind.ride

import com.velowind.ride.Pairs
import com.velowind.ride.Pairs.Daylight
import com.velowind.weather.RainSlot
import com.velowind.weather.Weather
import org.junit.Assert.assertEquals
import org.junit.Test

class PairsTest {
    private val sunset = 100_000L

    @Test fun daylightWithRoute() {
        assertEquals(Daylight.GOOD, Pairs.daylight(sunset, sunset - 31 * 60, sunset - 3 * 3600))
        assertEquals(Daylight.CLOSE, Pairs.daylight(sunset, sunset - 10 * 60, sunset - 3 * 3600))
        assertEquals(Daylight.DARK, Pairs.daylight(sunset, sunset + 60, sunset - 3 * 3600))
    }

    @Test fun daylightWithoutRoute() {
        assertEquals(Daylight.GOOD, Pairs.daylight(sunset, null, sunset - 2 * 3600))
        assertEquals(Daylight.CLOSE, Pairs.daylight(sunset, null, sunset - 1800))
        assertEquals(Daylight.DARK, Pairs.daylight(sunset, null, sunset + 1))
    }

    @Test fun hoursAndMinutes() {
        assertEquals("1:52", Pairs.hm(112 * 60L))
        assertEquals("0:05", Pairs.hm(5 * 60L))
        assertEquals("0:00", Pairs.hm(-10))
    }

    @Test fun rainAheadSkipsPastSlots() {
        val now = 10_000L
        val w = Weather(
            fetchedAt = now, lat = 0.0, lng = 0.0, windSpeedKmh = 0.0, windFromDeg = 0.0, gustKmh = 0.0,
            temperatureC = 10.0, feelsLikeC = 9.0, utcOffsetSeconds = 0,
            rain = listOf(RainSlot(now - 1800, 5.0), RainSlot(now - 600, 0.5), RainSlot(now + 900, 1.0)),
        )
        assertEquals(1.5, Pairs.rainAheadMm(w, now), 1e-9)
    }
}

class ZoneTest {
    private val zones = Pairs.sampleZones

    @Test fun zones() {
        assertEquals(0, Pairs.zoneIndex(100.0, zones))
        assertEquals(3, Pairs.zoneIndex(252.0, zones))
        assertEquals(3, Pairs.zoneIndex(262.0, zones))
        assertEquals(4, Pairs.zoneIndex(263.0, zones))
        assertEquals(6, Pairs.zoneIndex(5000.0, zones))
        assertEquals(null, Pairs.zoneIndex(200.0, emptyList()))
    }
}
