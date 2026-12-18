package com.velowind.net

import android.util.Log
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.HttpResponseState
import io.hammerhead.karooext.models.OnHttpResponse

/** GET requests through the Karoo's own connection (Wi-Fi, or the phone via the Hammerhead Companion app). */
object KarooHttp {
    private const val TAG = "Velowind"

    /** [onBody] runs only for a 200 answer; [onDone] always runs once the request ends. */
    fun get(karoo: KarooSystemService, url: String, onDone: () -> Unit = {}, onBody: (String) -> Unit) {
        var consumerId: String? = null
        consumerId = karoo.addConsumer<OnHttpResponse>(
            OnHttpResponse.MakeHttpRequest("GET", url, waitForConnection = false),
            onError = { msg ->
                Log.w(TAG, "request failed: $msg")
                onDone()
            },
        ) { event ->
            val state = event.state
            if (state is HttpResponseState.Complete) {
                consumerId?.let { karoo.removeConsumer(it) }
                val body = state.body
                if (state.statusCode == 200 && body != null) {
                    runCatching { onBody(String(body)) }.onFailure { Log.w(TAG, "could not read $url", it) }
                } else {
                    Log.w(TAG, "request: ${state.statusCode} ${state.error}")
                }
                onDone()
            }
        }
    }
}
