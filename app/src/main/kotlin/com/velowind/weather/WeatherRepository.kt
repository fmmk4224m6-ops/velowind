package com.velowind.weather

import android.content.Context
import android.location.Location
import android.util.Log
import com.velowind.net.KarooHttp
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.OnLocationChanged
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.StreamState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps the latest position, heading and weather.
 *
 * The heading comes from the Karoo's GPS and updates every second, so the relative wind follows every turn
 * without any network. The weather itself is downloaded from Open-Meteo through the Karoo system, which uses
 * Wi-Fi or the phone connection (Hammerhead Companion app), every [REFRESH_MS] or after moving [REFRESH_DISTANCE_M].
 *
 * The heading is smoothed over about two seconds and held while you ride slower than [HOLD_SPEED_MS],
 * where GPS direction wanders (traffic lights, walking). The last weather is kept on the Karoo, so
 * after a restart the fields show it straight away while it is less than [CACHE_MAX_AGE_MS] old.
 */
class WeatherRepository(
    private val context: Context,
    private val karoo: KarooSystemService,
    private val scope: CoroutineScope,
) {
    private val _weather = MutableStateFlow<Weather?>(null)
    val weather: StateFlow<Weather?> = _weather.asStateFlow()

    private val _heading = MutableStateFlow<Double?>(null)
    val heading: StateFlow<Double?> = _heading.asStateFlow()

    private var lastLocation: OnLocationChanged? = null
    @Volatile private var speedMs: Double? = null
    private val prefs by lazy { context.getSharedPreferences("weather", Context.MODE_PRIVATE) }
    private var fetching = false
    private var lastAttempt = 0L

    fun start() {
        restore()
        karoo.addConsumer<OnStreamState>(OnStreamState.StartStreaming(DataType.Type.SPEED)) { e ->
            speedMs = (e.state as? StreamState.Streaming)?.dataPoint?.let { it.values[DataType.Field.SPEED] ?: it.singleValue }
        }
        karoo.addConsumer<OnLocationChanged> { loc ->
            lastLocation = loc
            loc.orientation?.let { raw ->
                val prev = _heading.value
                val slow = (speedMs ?: Double.MAX_VALUE) < HOLD_SPEED_MS
                if (prev == null || !slow) _heading.value = WindMath.smoothHeading(prev, raw, HEADING_SMOOTHING)
            }
            maybeFetch()
        }
        scope.launch {
            while (isActive) {
                delay(60_000)
                maybeFetch()
            }
        }
    }

    private fun maybeFetch() {
        val loc = lastLocation ?: return
        if (fetching) return
        val now = System.currentTimeMillis()
        val current = _weather.value
        val stale = current == null || now - current.fetchedAt > REFRESH_MS
        val moved = current != null && distanceM(current.lat, current.lng, loc.lat, loc.lng) > REFRESH_DISTANCE_M
        // After a failed attempt, wait a minute before trying again.
        if (!(stale || moved) || now - lastAttempt < 60_000) return
        fetching = true
        lastAttempt = now
        KarooHttp.get(karoo, Weather.url(loc.lat, loc.lng), onDone = { fetching = false }) { body ->
            val weather = Weather.parse(body, loc.lat, loc.lng, System.currentTimeMillis())
            _weather.value = weather.copy(aqi = current?.aqi)
            save(body, weather)
            KarooHttp.get(karoo, Weather.airQualityUrl(loc.lat, loc.lng)) { aq ->
                val aqi = Weather.parseAirQuality(aq)
                _weather.value?.let { if (it.fetchedAt == weather.fetchedAt) _weather.value = it.copy(aqi = aqi) }
            }
        }
    }

    /** Keeps the last answer so a restart can show it at once. */
    private fun save(body: String, w: Weather) {
        prefs.edit().putString("body", body).putLong("at", w.fetchedAt)
            .putFloat("lat", w.lat.toFloat()).putFloat("lng", w.lng.toFloat()).apply()
    }

    private fun restore() {
        val body = prefs.getString("body", null) ?: return
        val at = prefs.getLong("at", 0)
        if (System.currentTimeMillis() - at > CACHE_MAX_AGE_MS) return
        runCatching {
            _weather.value = Weather.parse(body, prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lng", 0f).toDouble(), at)
        }.onFailure { Log.w(TAG, "could not restore weather", it) }
    }

    private fun distanceM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val out = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, out)
        return out[0]
    }

    companion object {
        private const val TAG = "Velowind"
        const val REFRESH_MS = 10 * 60 * 1000L
        const val REFRESH_DISTANCE_M = 5_000f
        const val CACHE_MAX_AGE_MS = 30 * 60 * 1000L
        /** 5 km/h. */
        const val HOLD_SPEED_MS = 5 / 3.6
        /** Each GPS update (once a second) moves the heading half way: about 2 seconds to settle. */
        const val HEADING_SMOOTHING = 0.5
    }
}
