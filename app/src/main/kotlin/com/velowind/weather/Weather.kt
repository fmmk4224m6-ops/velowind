package com.velowind.weather

import org.json.JSONObject

data class RainSlot(
    /** Start of the 15-minute slot, epoch seconds. */
    val time: Long,
    /** Rain in this 15-minute slot, mm. */
    val mm: Double,
    /** Chance of rain in the hour this slot falls in, 0–100, when the forecast has it. */
    val chancePct: Int? = null,
)

data class Weather(
    val fetchedAt: Long,
    val lat: Double,
    val lng: Double,
    val windSpeedKmh: Double,
    val windFromDeg: Double,
    val gustKmh: Double,
    val temperatureC: Double,
    val feelsLikeC: Double,
    /** Next hours in 15-minute slots: more than the 2 hours shown, so it lasts a while without signal. */
    val rain: List<RainSlot>,
    /** Offset from UTC at the forecast location, so times can be shown in local time. */
    val utcOffsetSeconds: Int,
    val humidityPct: Double = Double.NaN,
    val uvIndex: Double = Double.NaN,
    /** Today's sunrise and sunset, epoch seconds. */
    val sunrise: Long? = null,
    val sunset: Long? = null,
    /** European air quality index (0 = clean, 100+ = extremely poor), from a second request. */
    val aqi: Int? = null,
) {
    /** The 15-minute slots for the next 2 hours, starting with the one that is now. */
    fun rainAhead(nowEpochSec: Long): List<RainSlot> = rain.filter { it.time + SLOT_SEC > nowEpochSec }.take(SHOWN_SLOTS)

    /** False when the forecast no longer reaches 2 hours ahead. Nothing can be said about rain then, not even "dry". */
    fun knowsRain(nowEpochSec: Long): Boolean = rainAhead(nowEpochSec).size >= SHOWN_SLOTS

    /** Old enough to say from when it is, after [OLD_SEC]. */
    fun isOld(nowEpochSec: Long): Boolean = nowEpochSec - fetchedAt / 1000 > OLD_SEC

    /** Too old to show, after [EXPIRED_SEC]: the wind may have turned since. */
    fun isExpired(nowEpochSec: Long): Boolean = nowEpochSec - fetchedAt / 1000 > EXPIRED_SEC

    /** Minutes until rain starts, 0 if it is raining now, null if dry for the next 2 hours. */
    fun minutesUntilRain(nowEpochSec: Long): Int? {
        val first = rainAhead(nowEpochSec).firstOrNull { it.mm >= RAIN_THRESHOLD_MM } ?: return null
        return (((first.time - nowEpochSec).coerceAtLeast(0)) / 60).toInt()
    }

    /**
     * Chance of rain in the next 2 hours, 0–100: the highest chance among the slots where rain is
     * forecast, or among all of them when it stays dry. Null when the forecast has no chance.
     */
    fun rainChance(nowEpochSec: Long): Int? {
        val ahead = rainAhead(nowEpochSec)
        val wet = ahead.filter { it.mm >= RAIN_THRESHOLD_MM }
        return (wet.ifEmpty { ahead }).mapNotNull { it.chancePct }.maxOrNull()
    }

    companion object {
        /** Less than this per 15 minutes is treated as dry. */
        const val RAIN_THRESHOLD_MM = 0.1

        private const val SLOT_SEC = 15 * 60
        /** Slots on screen: 2 hours. */
        const val SHOWN_SLOTS = 8
        const val OLD_SEC = 30 * 60
        const val EXPIRED_SEC = 2 * 3600

        fun url(lat: Double, lng: Double): String =
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f".format(java.util.Locale.US, lat, lng) +
                "&current=wind_speed_10m,wind_direction_10m,wind_gusts_10m,temperature_2m,apparent_temperature,relative_humidity_2m,uv_index" +
                "&daily=sunrise,sunset&forecast_days=1" +
                "&minutely_15=precipitation&forecast_minutely_15=20" +
                "&hourly=precipitation_probability&forecast_hours=6" +
                "&wind_speed_unit=kmh&timeformat=unixtime&timezone=auto"

        fun airQualityUrl(lat: Double, lng: Double): String =
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f".format(java.util.Locale.US, lat, lng) +
                "&current=european_aqi&timeformat=unixtime"

        fun parseAirQuality(json: String): Int? {
            val current = JSONObject(json).optJSONObject("current") ?: return null
            return if (current.isNull("european_aqi")) null else current.getDouble("european_aqi").toInt()
        }

        fun parse(json: String, lat: Double, lng: Double, now: Long): Weather {
            val root = JSONObject(json)
            val current = root.getJSONObject("current")
            val m15 = root.getJSONObject("minutely_15")
            val times = m15.getJSONArray("time")
            val precip = m15.getJSONArray("precipitation")
            // Chance of rain is hourly; each 15-minute slot takes its hour's chance.
            val hourly = root.optJSONObject("hourly")
            val hTimes = hourly?.optJSONArray("time")
            val hChance = hourly?.optJSONArray("precipitation_probability")
            fun chanceAt(t: Long): Int? {
                if (hTimes == null || hChance == null) return null
                var found: Int? = null
                for (i in 0 until hTimes.length()) {
                    if (hTimes.getLong(i) <= t && !hChance.isNull(i)) found = hChance.getInt(i)
                }
                return found
            }
            val rain = (0 until times.length()).map { i ->
                val t = times.getLong(i)
                RainSlot(t, if (precip.isNull(i)) 0.0 else precip.getDouble(i), chanceAt(t))
            }
            val f = WindMath.BIKE_HEIGHT_FACTOR
            return Weather(
                fetchedAt = now,
                lat = lat,
                lng = lng,
                windSpeedKmh = current.getDouble("wind_speed_10m") * f,
                windFromDeg = current.getDouble("wind_direction_10m"),
                gustKmh = current.optDouble("wind_gusts_10m", current.getDouble("wind_speed_10m")) * f,
                temperatureC = current.optDouble("temperature_2m", Double.NaN),
                feelsLikeC = current.optDouble("apparent_temperature", Double.NaN),
                rain = rain,
                utcOffsetSeconds = root.optInt("utc_offset_seconds", 0),
                humidityPct = current.optDouble("relative_humidity_2m", Double.NaN),
                uvIndex = current.optDouble("uv_index", Double.NaN),
                sunrise = root.optJSONObject("daily")?.optJSONArray("sunrise")?.optLong(0)?.takeIf { it > 0 },
                sunset = root.optJSONObject("daily")?.optJSONArray("sunset")?.optLong(0)?.takeIf { it > 0 },
            )
        }

        /** Sample data for the field previews in the Karoo's page editor. */
        fun sample(now: Long): Weather {
            val start = now - now % 900
            val mm = listOf(0.0, 0.0, 0.2, 0.6, 1.4, 1.9, 0.8, 0.2)
            val chance = listOf(20, 20, 40, 55, 75, 80, 70, 50)
            return Weather(
                now * 1000, 0.0, 0.0, 12.0, 80.0, 18.0, 12.0, 9.0, mm.mapIndexed { i, v -> RainSlot(start + i * 900L, v, chance[i]) }, 0,
                humidityPct = 72.0, uvIndex = 2.0, sunrise = now - 6 * 3600, sunset = now + 6720, aqi = 18,
            )
        }
    }
}
