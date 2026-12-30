package com.velowind

import com.velowind.fields.AirQualityField
import com.velowind.fields.DaylightEtaField
import com.velowind.fields.DestinationRainField
import com.velowind.fields.EtaSunsetField
import com.velowind.fields.FeelsAirField
import com.velowind.fields.HeadwindGustField
import com.velowind.fields.PowerWindField
import com.velowind.fields.PowerZoneField
import com.velowind.render.Fonts
import com.velowind.fields.RainAmountField
import com.velowind.fields.SpeedWindField
import com.velowind.ride.RideValues
import com.velowind.fields.FeelsLikeField
import com.velowind.fields.HeadwindField
import com.velowind.fields.HumidityField
import com.velowind.fields.NextRainField
import com.velowind.fields.SunsetField
import com.velowind.fields.UvField
import com.velowind.fields.RainField
import com.velowind.fields.RouteForecastField
import com.velowind.route.RouteRepository
import com.velowind.fields.WindGaugeField
import com.velowind.fields.WindSpeedField
import com.velowind.weather.WeatherRepository
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.KarooExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class VelowindExtension : KarooExtension(EXTENSION_ID, BuildConfig.VERSION_NAME) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val karoo by lazy { KarooSystemService(this) }
    private val repo by lazy { WeatherRepository(this, karoo, scope) }
    private val route by lazy { RouteRepository(karoo, scope) }
    private val ride by lazy { RideValues(karoo) }

    override val types by lazy {
        listOf(
            WindGaugeField(EXTENSION_ID, repo),
            HeadwindField(EXTENSION_ID, repo),
            WindSpeedField(EXTENSION_ID, repo),
            RainField(EXTENSION_ID, repo),
            NextRainField(EXTENSION_ID, repo),
            SunsetField(EXTENSION_ID, repo),
            UvField(EXTENSION_ID, repo),
            AirQualityField(EXTENSION_ID, repo),
            FeelsLikeField(EXTENSION_ID, repo),
            HumidityField(EXTENSION_ID, repo),
            RouteForecastField(EXTENSION_ID, repo, route),
            HeadwindGustField(EXTENSION_ID, repo, ride),
            RainAmountField(EXTENSION_ID, repo, ride),
            FeelsAirField(EXTENSION_ID, repo, ride),
            DaylightEtaField(EXTENSION_ID, repo, ride),
            SpeedWindField(EXTENSION_ID, repo, ride),
            PowerWindField(EXTENSION_ID, repo, ride),
            DestinationRainField(EXTENSION_ID, repo, ride),
            EtaSunsetField(EXTENSION_ID, repo, ride),
            PowerZoneField(EXTENSION_ID, repo, ride),
        )
    }

    override fun onCreate() {
        super.onCreate()
        Fonts.init(this)
        karoo.connect()
        repo.start()
        route.start()
        ride.start()
    }

    override fun onDestroy() {
        scope.cancel()
        karoo.disconnect()
        super.onDestroy()
    }

    companion object {
        const val EXTENSION_ID = "velowind"
    }
}
