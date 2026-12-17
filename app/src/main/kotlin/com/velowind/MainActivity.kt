package com.velowind

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** The app icon on the Karoo opens this short explanation; the real work happens in the ride fields. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 20f
                setPadding(40, 40, 40, 40)
                text = getString(R.string.main_text, BuildConfig.VERSION_NAME)
            },
        )
    }
}
