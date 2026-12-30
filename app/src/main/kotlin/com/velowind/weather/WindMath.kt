package com.velowind.weather

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Whether the wind is mostly against you, mostly behind you, or mostly from the side. */
enum class WindKind { HEAD, TAIL, CROSS }

data class RelativeWind(
    /** Where the wind comes from, relative to your heading: 0 = straight ahead, 90 = from the right, 180 = from behind. */
    val relativeAngle: Double,
    /** Part of the wind blowing against you, in km/h. Negative means it pushes you (tailwind). */
    val headwindComponent: Double,
    /** Part of the wind hitting you from the side, in km/h (always positive). */
    val crossComponent: Double,
    val kind: WindKind,
    /** Short words for the side the wind comes from, e.g. "front right". */
    val sideLabel: String,
) {
    /** The one number that matters most: the head, tail or side part, whichever [kind] is. Always positive. */
    val main: Double get() = if (kind == WindKind.CROSS) crossComponent else abs(headwindComponent)
}

object WindMath {
    /**
     * Forecasts give the wind at 10 m above the ground. On a bike, about 1.5 m up, you feel roughly
     * 65% of it (log wind profile over open country with hedges and trees). Every wind number in
     * Velowind is lowered by this, gusts too.
     */
    const val BIKE_HEIGHT_FACTOR = 0.65

    /** From about 60° to 120° off your heading (either side), the side part is the larger one. */
    private const val CROSS_COS = 0.5

    /** [windFromDeg] is the meteorological direction the wind blows FROM; [headingDeg] is the direction you ride. */
    fun relative(windSpeedKmh: Double, windFromDeg: Double, headingDeg: Double): RelativeWind {
        val rel = normalize(windFromDeg - headingDeg)
        val c = cos(Math.toRadians(rel))
        val head = windSpeedKmh * c
        return RelativeWind(
            relativeAngle = rel,
            headwindComponent = head,
            crossComponent = abs(windSpeedKmh * sin(Math.toRadians(rel))),
            kind = when {
                c >= CROSS_COS -> WindKind.HEAD
                c <= -CROSS_COS -> WindKind.TAIL
                else -> WindKind.CROSS
            },
            sideLabel = sideLabel(rel),
        )
    }

    fun normalize(deg: Double): Double = ((deg % 360) + 360) % 360

    fun sideLabel(rel: Double): String {
        val a = normalize(rel)
        return when {
            a < 22.5 || a >= 337.5 -> "ahead"
            a < 67.5 -> "front right"
            a < 112.5 -> "right"
            a < 157.5 -> "behind right"
            a < 202.5 -> "behind"
            a < 247.5 -> "behind left"
            a < 292.5 -> "left"
            else -> "front left"
        }
    }

    /** True when the wind comes mostly from the side. */
    fun isCross(rel: RelativeWind): Boolean = rel.kind == WindKind.CROSS

    /**
     * Smooths a compass heading (degrees) towards [next] by [f] (0–1), the short way round,
     * so 350° and 10° average to 0°, not 180°.
     */
    fun smoothHeading(prev: Double?, next: Double, f: Double): Double {
        if (prev == null) return normalize(next)
        val diff = ((next - prev + 540) % 360) - 180
        return normalize(prev + diff * f)
    }
}
