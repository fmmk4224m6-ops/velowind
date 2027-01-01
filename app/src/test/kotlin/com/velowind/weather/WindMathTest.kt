package com.velowind.weather

import org.junit.Assert.assertEquals
import org.junit.Test

class WindMathTest {
    @Test
    fun windStraightAheadIsFullHeadwind() {
        val r = WindMath.relative(20.0, windFromDeg = 90.0, headingDeg = 90.0)
        assertEquals(0.0, r.relativeAngle, 0.001)
        assertEquals(20.0, r.headwindComponent, 0.001)
        assertEquals(WindKind.HEAD, r.kind)
        assertEquals("ahead", r.sideLabel)
    }

    @Test
    fun windFromBehindIsTailwind() {
        val r = WindMath.relative(20.0, windFromDeg = 270.0, headingDeg = 90.0)
        assertEquals(180.0, r.relativeAngle, 0.001)
        assertEquals(-20.0, r.headwindComponent, 0.001)
        assertEquals(WindKind.TAIL, r.kind)
    }

    @Test
    fun windFromFrontRightWrapsPastNorth() {
        // Riding north-west (315), wind from north-east (45): 90 degrees to the right.
        val r = WindMath.relative(10.0, windFromDeg = 45.0, headingDeg = 315.0)
        assertEquals(90.0, r.relativeAngle, 0.001)
        assertEquals("right", r.sideLabel)
        assertEquals(true, WindMath.isCross(r))
        assertEquals(WindKind.CROSS, r.kind)
        assertEquals(10.0, r.main, 0.001)
    }

    @Test
    fun kindChangesAtSixtyDegrees() {
        assertEquals(WindKind.HEAD, WindMath.relative(10.0, 55.0, 0.0).kind)
        assertEquals(WindKind.CROSS, WindMath.relative(10.0, 65.0, 0.0).kind)
        assertEquals(WindKind.CROSS, WindMath.relative(10.0, 115.0, 0.0).kind)
        assertEquals(WindKind.TAIL, WindMath.relative(10.0, 125.0, 0.0).kind)
        // Tailwind's main number is positive.
        assertEquals(10.0, WindMath.relative(10.0, 180.0, 0.0).main, 0.001)
    }

    @Test
    fun headingSmoothingGoesTheShortWay() {
        assertEquals(0.0, WindMath.smoothHeading(350.0, 10.0, 0.5), 0.001)
        assertEquals(355.0, WindMath.smoothHeading(10.0, 340.0, 0.5), 0.001)
        assertEquals(90.0, WindMath.smoothHeading(null, 90.0, 0.5), 0.001)
    }

    @Test
    fun parseLowersWindToBikeHeight() {
        val json = """{"utc_offset_seconds":3600,"current":{"wind_speed_10m":20,"wind_direction_10m":90,"wind_gusts_10m":40},
            "minutely_15":{"time":[1000,1900],"precipitation":[0,0.5]},
            "hourly":{"time":[0,3600],"precipitation_probability":[30,80]}}"""
        val w = Weather.parse(json, 0.0, 0.0, 0)
        assertEquals(13.0, w.windSpeedKmh, 0.001)
        assertEquals(26.0, w.gustKmh, 0.001)
        assertEquals(30, w.rain[0].chancePct)
        assertEquals(30, w.rain[1].chancePct)
        assertEquals(30, w.rainChance(0))
    }

    @Test
    fun rainCountdown() {
        val now = 1_000_000L
        val start = now - now % 900
        val slots = listOf(0.0, 0.0, 0.5, 1.0).mapIndexed { i, mm -> RainSlot(start + i * 900L, mm) }
        val w = Weather(0, 0.0, 0.0, 10.0, 0.0, 15.0, 10.0, 8.0, slots, 0)
        assertEquals(((start + 1800 - now) / 60).toInt(), w.minutesUntilRain(now))
        val dry = w.copy(rain = slots.map { it.copy(mm = 0.0) })
        assertEquals(null, dry.minutesUntilRain(now))
    }

    @Test
    fun rainIsUnknownOnceTheForecastNoLongerReachesTwoHours() {
        val start = 900_000L
        val w = Weather(start * 1000, 0.0, 0.0, 10.0, 0.0, 15.0, 10.0, 8.0, (0 until 20).map { RainSlot(start + it * 900L, if (it == 9) 1.0 else 0.0) }, 0)
        assertEquals(true, w.knowsRain(start))
        assertEquals(null, w.minutesUntilRain(start)) // 2 h 15 min away: not on screen yet
        assertEquals(105, w.minutesUntilRain(start + 1800))
        assertEquals(start + 7200, w.rainAhead(start + 7200).first().time) // the first bar is always now
        assertEquals(true, w.knowsRain(start + 12 * 900 + 899))
        assertEquals(false, w.knowsRain(start + 13 * 900))
    }

    @Test
    fun forecastGetsOldAndThenExpires() {
        val w = Weather(1_000_000L, 0.0, 0.0, 10.0, 0.0, 15.0, 10.0, 8.0, emptyList(), 0)
        assertEquals(false, w.isOld(1000 + 1800))
        assertEquals(true, w.isOld(1000 + 1801))
        assertEquals(false, w.isExpired(1000 + 7200))
        assertEquals(true, w.isExpired(1000 + 7201))
    }
}
