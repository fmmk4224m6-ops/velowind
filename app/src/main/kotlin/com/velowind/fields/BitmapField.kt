package com.velowind.fields

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.RemoteViews
import com.velowind.R
import com.velowind.render.FieldState
import com.velowind.render.Palette
import com.velowind.weather.Weather
import com.velowind.weather.WeatherRepository
import com.velowind.weather.WindMath
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.DataPoint
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/** A Karoo data field that Velowind draws itself, as a picture refreshed once a second. */
abstract class BitmapField(
    extension: String,
    typeId: String,
    private val repo: WeatherRepository,
) : DataTypeImpl(extension, typeId) {

    abstract fun draw(canvas: Canvas, w: Int, h: Int, palette: Palette, state: FieldState)

    /** True while drawing the sample shown in the Karoo's page editor. */
    protected var previewing = false
        private set

    /** The number this field stands for, so the Karoo can also use it as a plain numeric value. */
    open fun value(state: FieldState): Double? = null

    private fun currentState(preview: Boolean): FieldState {
        val now = System.currentTimeMillis()
        if (preview) {
            val sample = Weather.sample(now / 1000)
            return FieldState(sample, WindMath.relative(sample.windSpeedKmh, sample.windFromDeg, 45.0), now / 1000)
        }
        val weather = repo.weather.value
        val heading = repo.heading.value
        val rel = if (weather != null && heading != null) WindMath.relative(weather.windSpeedKmh, weather.windFromDeg, heading) else null
        return FieldState(weather, rel, now / 1000)
    }

    private val ticker = flow {
        while (true) {
            emit(Unit)
            delay(1000)
        }
    }

    override fun startStream(emitter: Emitter<StreamState>) {
        val job = CoroutineScope(Dispatchers.IO).launch {
            ticker.collect {
                val v = value(currentState(preview = false))
                emitter.onNext(
                    if (v == null) StreamState.Searching
                    else StreamState.Streaming(DataPoint(dataTypeId, mapOf(DataType.Field.SINGLE to v))),
                )
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val w = config.viewSize.first.coerceIn(1, MAX_PX)
        val h = config.viewSize.second.coerceIn(1, MAX_PX)
        val job = CoroutineScope(Dispatchers.IO).launch {
            // Always draw the newest heading and weather, once a second (the most the Karoo accepts).
            // Nothing is queued, so the picture never falls behind your turns.
            while (isActive) {
                val started = System.currentTimeMillis()
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                previewing = config.preview
                draw(Canvas(bitmap), w, h, Palette.forContext(context), currentState(config.preview))
                val views = RemoteViews(context.packageName, R.layout.field_image)
                views.setImageViewBitmap(R.id.field_image, bitmap)
                emitter.updateView(views)
                delay((FRAME_MS - (System.currentTimeMillis() - started)).coerceAtLeast(50))
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    companion object {
        private const val MAX_PX = 800
        private const val FRAME_MS = 1000L
    }
}
