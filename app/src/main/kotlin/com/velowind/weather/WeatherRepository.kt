package com.velowind.weather

import android.location.Location
import android.util.Log
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.HttpResponseState
import io.hammerhead.karooext.models.OnHttpResponse
import io.hammerhead.karooext.models.OnLocationChanged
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
 */
class WeatherRepository(private val karoo: KarooSystemService, private val scope: CoroutineScope) {
    private val _weather = MutableStateFlow<Weather?>(null)
    val weather: StateFlow<Weather?> = _weather.asStateFlow()

    private val _heading = MutableStateFlow<Double?>(null)
    val heading: StateFlow<Double?> = _heading.asStateFlow()

    private var lastLocation: OnLocationChanged? = null
    private var fetching = false
    private var lastAttempt = 0L

    fun start() {
        karoo.addConsumer<OnLocationChanged> { loc ->
            lastLocation = loc
            loc.orientation?.let { _heading.value = WindMath.normalize(it) }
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
        var consumerId: String? = null
        consumerId = karoo.addConsumer<OnHttpResponse>(
            OnHttpResponse.MakeHttpRequest("GET", Weather.url(loc.lat, loc.lng), waitForConnection = false),
            onError = { msg ->
                Log.w(TAG, "weather request failed: $msg")
                fetching = false
            },
        ) { event ->
            val state = event.state
            if (state is HttpResponseState.Complete) {
                fetching = false
                consumerId?.let { karoo.removeConsumer(it) }
                val body = state.body
                if (state.statusCode == 200 && body != null) {
                    runCatching { Weather.parse(String(body), loc.lat, loc.lng, System.currentTimeMillis()) }
                        .onSuccess { _weather.value = it }
                        .onFailure { Log.w(TAG, "could not read weather", it) }
                } else {
                    Log.w(TAG, "weather request: ${state.statusCode} ${state.error}")
                }
            }
        }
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
    }
}
