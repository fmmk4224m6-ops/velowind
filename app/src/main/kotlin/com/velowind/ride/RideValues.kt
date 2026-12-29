package com.velowind.ride

import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UserProfile

/** The Karoo's own ride values that the double fields pair with weather. Null until the Karoo sends them. */
class RideValues(private val karoo: KarooSystemService) {
    @Volatile var speedMs: Double? = null; private set
    @Volatile var powerW: Double? = null; private set
    @Volatile var power3sW: Double? = null; private set
    /** Power zones from the Karoo rider profile, as (min, max) watts, Z1 first. */
    @Volatile var powerZones: List<Pair<Int, Int>> = emptyList(); private set
    @Volatile var distanceToDestinationM: Double? = null; private set
    @Volatile var timeToDestinationMs: Double? = null; private set

    fun start() {
        follow(DataType.Type.SPEED, DataType.Field.SPEED) { speedMs = it }
        follow(DataType.Type.POWER, DataType.Field.POWER) { powerW = it }
        follow(DataType.Type.SMOOTHED_3S_AVERAGE_POWER, DataType.Field.SMOOTHED_3S_AVERAGE_POWER) { power3sW = it }
        karoo.addConsumer<UserProfile> { profile -> powerZones = profile.powerZones.map { it.min to it.max } }
        follow(DataType.Type.DISTANCE_TO_DESTINATION, DataType.Field.DISTANCE_TO_DESTINATION) { distanceToDestinationM = it }
        follow(DataType.Type.TIME_TO_DESTINATION, DataType.Field.TIME_TO_DESTINATION) { timeToDestinationMs = it }
    }

    private fun follow(type: String, field: String, set: (Double?) -> Unit) {
        karoo.addConsumer<OnStreamState>(OnStreamState.StartStreaming(type)) { e ->
            val s = e.state
            set(if (s is StreamState.Streaming) s.dataPoint.values[field] ?: s.dataPoint.singleValue else null)
        }
    }

    /** Arrival time, epoch seconds, while following a route. */
    fun etaSec(nowSec: Long): Long? = timeToDestinationMs?.takeIf { it > 0 }?.let { nowSec + (it / 1000).toLong() }
}
