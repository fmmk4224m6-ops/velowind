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
}
