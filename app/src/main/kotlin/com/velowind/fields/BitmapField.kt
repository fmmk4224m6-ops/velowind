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

    /**
     * True while drawing the sample shown in the Karoo's page editor. Kept per drawing thread, so a
     * field shown in the editor and on a ride page at the same time never mixes the two.
     */
    protected val previewing: Boolean get() = drawingPreview.get() == true

    /** The number this field stands for, so the Karoo can also use it as a plain numeric value. */
    open fun value(state: FieldState): Double? = null

    private fun currentState(preview: Boolean): FieldState {
        val now = System.currentTimeMillis()
        if (preview) {
            val sample = Weather.sample(now / 1000)
            return FieldState(sample, WindMath.relative(sample.windSpeedKmh, sample.windFromDeg, 45.0), now / 1000, preview = true)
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
            // Nothing is queued, so the picture never falls behind your turns. Two pictures are reused
            // in turn (no new memory each second), and a frame that looks the same as the last one
            // is not sent at all: most weather fields change only every few minutes.
            val frames = arrayOf(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888), Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
            var shown = -1
            var lastSent = 0L
            while (isActive) {
                val started = System.currentTimeMillis()
                val next = if (shown == 0) 1 else 0
                val bitmap = frames[next]
                bitmap.eraseColor(0)
                drawingPreview.set(config.preview)
                try {
                    draw(Canvas(bitmap), w, h, Palette.forContext(context), currentState(config.preview))
                } finally {
                    drawingPreview.set(false)
                }
                val same = shown >= 0 && bitmap.sameAs(frames[shown])
                if (!same || started - lastSent > RESEND_MS) {
                    val views = RemoteViews(context.packageName, R.layout.field_image)
                    views.setImageViewBitmap(R.id.field_image, bitmap)
                    emitter.updateView(views)
                    shown = next
                    lastSent = started
                }
                delay((FRAME_MS - (System.currentTimeMillis() - started)).coerceAtLeast(50))
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    companion object {
        private const val MAX_PX = 800
        private const val FRAME_MS = 1000L
        /** Even an unchanged picture is sent again after this long, in case the Karoo dropped one. */
        private const val RESEND_MS = 30_000L
        private val drawingPreview = ThreadLocal<Boolean>()
    }
}
