package com.example.textanimation.ads

import android.app.Activity
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Asks for consent where required, then starts the ad SDK. Call only when online. */
object ConsentManager {
    private val started = MutableStateFlow(false)
    private var asked = false

    /** True once ads may be requested. */
    val ready: StateFlow<Boolean> = started

    fun ensureConsent(activity: Activity) {
        if (asked) return
        asked = true
        try {
            val information = UserMessagingPlatform.getConsentInformation(activity)
            information.requestConsentInfoUpdate(
                activity,
                ConsentRequestParameters.Builder().build(),
                { UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { start(activity, information) } },
                { asked = false; start(activity, information) },
            )
        } catch (e: Exception) {
            asked = false
        }
    }

    private fun start(activity: Activity, information: ConsentInformation) {
        if (started.value || !information.canRequestAds()) return
        try {
            MobileAds.initialize(activity.applicationContext)
            started.value = true
        } catch (e: Exception) {
            // No ads this session.
        }
    }
}
