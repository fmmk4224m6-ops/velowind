package com.velowind.weather

import kotlin.math.abs
import kotlin.math.cos

/** Whether the wind is mostly against you or mostly behind you. */
enum class WindKind { HEAD, TAIL }

data class RelativeWind(
    /** Where the wind comes from, relative to your heading: 0 = straight ahead, 90 = from the right, 180 = from behind. */
    val relativeAngle: Double,
    /** Part of the wind blowing against you, in km/h. Negative means it pushes you (tailwind). */
    val headwindComponent: Double,
    val kind: WindKind,
    /** Short words for the side the wind comes from, e.g. "front right". */
    val sideLabel: String,
)

object WindMath {
    /** [windFromDeg] is the meteorological direction the wind blows FROM; [headingDeg] is the direction you ride. */
    fun relative(windSpeedKmh: Double, windFromDeg: Double, headingDeg: Double): RelativeWind {
        val rel = normalize(windFromDeg - headingDeg)
        val head = windSpeedKmh * cos(Math.toRadians(rel))
        return RelativeWind(
            relativeAngle = rel,
            headwindComponent = head,
            kind = if (head >= 0) WindKind.HEAD else WindKind.TAIL,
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

    /** True when the wind comes almost straight from the side. */
    fun isCross(rel: RelativeWind): Boolean = abs(cos(Math.toRadians(rel.relativeAngle))) < 0.26
}
