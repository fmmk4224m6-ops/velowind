package com.velowind.render

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/** Colours from the Velowind design (version 4). The Karoo's day/night setting picks which one is used. */
data class Palette(
    val bg: Int, val line: Int, val text: Int, val muted: Int, val tick: Int, val tickMajor: Int,
    val green: Int, val orange: Int, val red: Int, val rainLight: Int, val rainHeavy: Int,
) {
    companion object {
        val NIGHT = Palette(
            bg = c("#000000"), line = c("#2A2F36"), text = c("#F2F4F7"), muted = c("#A7B0BB"),
            tick = c("#3A4048"), tickMajor = c("#9AA4B2"), green = c("#5CCB7E"), orange = c("#F0A04B"),
            red = c("#F0645A"), rainLight = c("#2E4A75"), rainHeavy = c("#8DB8FF"),
        )
        val DAY = Palette(
            bg = c("#FFFFFF"), line = c("#E1E5EA"), text = c("#15181D"), muted = c("#5C6570"),
            tick = c("#CBD1D8"), tickMajor = c("#2A2F36"), green = c("#1E8E4A"), orange = c("#C9670F"),
            red = c("#CC3326"), rainLight = c("#C9DAF5"), rainHeavy = c("#1B47B8"),
        )

        fun forContext(context: Context): Palette {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (night == Configuration.UI_MODE_NIGHT_YES) NIGHT else DAY
        }

        private fun c(hex: String) = Color.parseColor(hex)

        /** Blend from [a] to [b]; [f] between 0 and 1. */
        fun mix(a: Int, b: Int, f: Float): Int {
            val t = f.coerceIn(0f, 1f)
            fun ch(x: Int, y: Int) = (x + (y - x) * t).toInt()
            return Color.rgb(ch(Color.red(a), Color.red(b)), ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)))
        }
    }
}
