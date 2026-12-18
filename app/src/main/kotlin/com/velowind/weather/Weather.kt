package com.velowind.weather

import org.json.JSONObject

data class RainSlot(
    /** Start of the 15-minute slot, epoch seconds. */
    val time: Long,
    /** Rain in this 15-minute slot, mm. */
    val mm: Double,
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
    /** Next 2 hours in 15-minute slots. */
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
    /** Minutes until rain starts, 0 if it is raining now, null if dry for the whole forecast. */
    fun minutesUntilRain(nowEpochSec: Long): Int? {
        val first = rain.firstOrNull { it.mm >= RAIN_THRESHOLD_MM && it.time + 15 * 60 > nowEpochSec } ?: return null
        return (((first.time - nowEpochSec).coerceAtLeast(0)) / 60).toInt()
    }

    companion object {
        /** Less than this per 15 minutes is treated as dry. */
        const val RAIN_THRESHOLD_MM = 0.1

        fun url(lat: Double, lng: Double): String =
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f".format(java.util.Locale.US, lat, lng) +
                "&current=wind_speed_10m,wind_direction_10m,wind_gusts_10m,temperature_2m,apparent_temperature,relative_humidity_2m,uv_index" +
                "&daily=sunrise,sunset&forecast_days=1" +
                "&minutely_15=precipitation&forecast_minutely_15=8" +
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
            val rain = (0 until times.length()).map { i ->
                RainSlot(times.getLong(i), if (precip.isNull(i)) 0.0 else precip.getDouble(i))
            }
            return Weather(
                fetchedAt = now,
                lat = lat,
                lng = lng,
                windSpeedKmh = current.getDouble("wind_speed_10m"),
                windFromDeg = current.getDouble("wind_direction_10m"),
                gustKmh = current.optDouble("wind_gusts_10m", current.getDouble("wind_speed_10m")),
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
            val mm = listOf(0.0, 0.0, 0.0, 0.4, 1.2, 2.1, 0.9, 0.2)
            return Weather(
                now, 0.0, 0.0, 18.0, 80.0, 27.0, 12.0, 9.0, mm.mapIndexed { i, v -> RainSlot(start + i * 900L, v) }, 0,
                humidityPct = 72.0, uvIndex = 2.0, sunrise = now - 6 * 3600, sunset = now + 6720, aqi = 18,
            )
        }
    }
}
