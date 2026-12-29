package com.velowind.render

import android.content.Context
import android.graphics.Typeface

/**
 * The Karoo's own lettering: IBM Plex Sans Condensed (SIL Open Font License 1.1, see
 * assets/licences/IBM-Plex-OFL.txt), bundled so every Velowind field matches the Karoo's fields.
 */
object Fonts {
    @Volatile var value: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL); private set
    @Volatile var title: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); private set

    fun init(context: Context) {
        runCatching {
            value = Typeface.createFromAsset(context.assets, "fonts/ibm_plex_sans_condensed_medium.ttf")
            title = Typeface.createFromAsset(context.assets, "fonts/ibm_plex_sans_condensed_semibold.ttf")
        }
    }
}
