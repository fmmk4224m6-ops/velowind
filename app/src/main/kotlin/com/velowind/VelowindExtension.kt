package com.velowind

import com.velowind.fields.HeadwindField
import com.velowind.fields.RainField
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
    private val repo by lazy { WeatherRepository(karoo, scope) }

    override val types by lazy {
        listOf(
            WindGaugeField(EXTENSION_ID, repo),
            HeadwindField(EXTENSION_ID, repo),
            WindSpeedField(EXTENSION_ID, repo),
            RainField(EXTENSION_ID, repo),
        )
    }

    override fun onCreate() {
        super.onCreate()
        karoo.connect()
        repo.start()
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
