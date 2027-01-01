package com.velowind.route

import com.velowind.net.KarooHttp
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.OnNavigationState
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.StreamState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Follows the route the Karoo is navigating, how far along it you are and your average speed,
 * and downloads the hourly forecast for points along the route (again every [REFRESH_MS]).
 */
class RouteRepository(private val karoo: KarooSystemService, private val scope: CoroutineScope) {
    @Volatile private var line: RouteLine? = null
    @Volatile private var routeKey: String? = null
    @Volatile private var points: List<RoutePoint> = emptyList()
    @Volatile private var forecasts: List<PointForecast>? = null
    @Volatile private var forecastKey: String? = null
    @Volatile private var fetchedAt = 0L
    /** When the forecast on screen came in, epoch ms. */
    @Volatile private var receivedAt = 0L
    @Volatile private var fetching = false
    @Volatile private var distanceToDestinationM: Double? = null
    @Volatile private var avgSpeedMs: Double? = null

    /** Why there is no chart yet, for the field to show. */
    enum class Status { NO_ROUTE, LOADING, READY }

    fun start() {
        karoo.addConsumer<OnNavigationState> { event ->
            val nav = event.state
            if (nav is OnNavigationState.NavigationState.NavigatingRoute) {
                val key = nav.routePolyline.hashCode().toString() + nav.reversed
                if (key != routeKey) {
                    val decoded = Polyline.decode(nav.routePolyline, 5)
                    val newLine = RouteLine(if (nav.reversed) decoded.reversed() else decoded)
                    line = newLine
                    points = if (newLine.points.size >= 2) RouteForecast.samplePoints(newLine) else emptyList()
                    routeKey = key
                    forecasts = null
                    maybeFetch(force = true)
                }
            } else {
                line = null
                routeKey = null
                points = emptyList()
                forecasts = null
            }
        }
        karoo.addConsumer<OnStreamState>(OnStreamState.StartStreaming(DataType.Type.DISTANCE_TO_DESTINATION)) { e ->
            val s = e.state
            distanceToDestinationM = if (s is StreamState.Streaming) s.dataPoint.values[DataType.Field.DISTANCE_TO_DESTINATION] ?: s.dataPoint.singleValue else null
        }
        karoo.addConsumer<OnStreamState>(OnStreamState.StartStreaming(DataType.Type.AVERAGE_SPEED)) { e ->
            val s = e.state
            avgSpeedMs = (s as? StreamState.Streaming)?.dataPoint?.singleValue
        }
        scope.launch {
            while (isActive) {
                delay(60_000)
                maybeFetch(force = false)
            }
        }
    }

    private fun maybeFetch(force: Boolean) {
        val pts = points
        val key = routeKey ?: return
        if (pts.isEmpty() || fetching) return
        val now = System.currentTimeMillis()
        if (!force && forecasts != null && now - fetchedAt < REFRESH_MS) return
        if (!force && forecasts == null && now - fetchedAt < 60_000) return
        fetching = true
        fetchedAt = now
        KarooHttp.get(karoo, RouteForecast.url(pts), onDone = { fetching = false }) { body ->
            val parsed = RouteForecast.parse(body)
            if (routeKey == key && parsed.size == pts.size) {
                forecasts = parsed
                forecastKey = key
                receivedAt = System.currentTimeMillis()
            }
        }
    }

    fun status(): Status = when {
        line == null -> Status.NO_ROUTE
        forecasts == null || forecastKey != routeKey -> Status.LOADING
        else -> Status.READY
    }

    /** When the forecast came in (epoch seconds) once it is over an hour old, for the field to show. */
    fun oldSince(nowSec: Long): Long? = (receivedAt / 1000).takeIf { forecasts != null && nowSec - it > OLD_SEC }

    fun chart(nowSec: Long): RouteChart? {
        val l = line ?: return null
        val fc = forecasts ?: return null
        if (forecastKey != routeKey) return null
        val length = l.lengthM
        val progress = distanceToDestinationM?.let { (length - it).coerceIn(0.0, length) } ?: 0.0
        val speed = avgSpeedMs?.takeIf { it > 2.0 } ?: DEFAULT_SPEED_MS
        return RouteForecast.chart(points, fc, length, progress, speed, nowSec)
    }

    companion object {
        const val REFRESH_MS = 30 * 60 * 1000L
        private const val OLD_SEC = 3600L
        /** 25 km/h, used until the ride has a real average speed. */
        const val DEFAULT_SPEED_MS = 25 / 3.6
    }
}
