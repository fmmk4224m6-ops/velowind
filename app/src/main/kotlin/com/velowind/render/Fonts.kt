package com.velowind.render

import android.content.Context
import android.graphics.Typeface

/**
 * The Karoo's own lettering: IBM Plex Sans Condensed (SIL Open Font License 1.1, see
 * assets/licences/IBM-Plex-OFL.txt), bundled so every Velowind field matches the Karoo's fields.
 */
object Fonts {
    /** Big numbers: Regular, like the Karoo's. */
    @Volatile var value: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL); private set
    /** Field titles: Medium. */
    @Volatile var title: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL); private set
    /** Small labels over a second value (GUST, AIR, ETA): SemiBold. */
    @Volatile var label: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); private set

    fun init(context: Context) {
        runCatching {
            value = Typeface.createFromAsset(context.assets, "fonts/ibm_plex_sans_condensed_regular.ttf")
            title = Typeface.createFromAsset(context.assets, "fonts/ibm_plex_sans_condensed_medium.ttf")
            label = Typeface.createFromAsset(context.assets, "fonts/ibm_plex_sans_condensed_semibold.ttf")
        }
    }
}
