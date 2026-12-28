package com.example.textanimation.ads

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class AdOutcome { SHOWN, SKIPPED, FAILED }

interface InterstitialLoader {
    suspend fun load(): Boolean
    suspend fun showAndWait(): AdOutcome
}

/** An ad never blocks or breaks an export: every outcome lets it continue. */
class AdManager(
    private val loader: InterstitialLoader,
    private val offline: () -> Boolean,
    private val timeoutMs: Long = 8_000,
) {
    suspend fun beforeExport(): AdOutcome {
        if (offline()) return AdOutcome.SKIPPED
        return try {
            // The time limit covers loading only, never an ad that is on screen.
            if (withTimeoutOrNull(timeoutMs) { loader.load() } == true) loader.showAndWait() else AdOutcome.FAILED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AdOutcome.FAILED
        }
    }
}

private const val INTERSTITIAL_TEST_ID = "ca-app-pub-3940256099942544/1033173712"

class AdMobInterstitial(private val activity: () -> Activity?) : InterstitialLoader {
    private var ad: InterstitialAd? = null

    override suspend fun load(): Boolean = withContext(Dispatchers.Main) {
        val context = activity()
        if (context == null || !ConsentManager.ready.value) {
            false
        } else {
            suspendCancellableCoroutine { continuation ->
                InterstitialAd.load(
                    context,
                    INTERSTITIAL_TEST_ID,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(loaded: InterstitialAd) {
                            ad = loaded
                            if (continuation.isActive) continuation.resume(true)
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    },
                )
            }
        }
    }

    override suspend fun showAndWait(): AdOutcome = withContext(Dispatchers.Main) {
        val current = ad
        val host = activity()
        ad = null
        // Never put an ad over a screen the user has left.
        val visible = (host as? ComponentActivity)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
        if (current == null || host == null || !visible) {
            AdOutcome.FAILED
        } else {
            suspendCancellableCoroutine { continuation ->
                current.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        if (continuation.isActive) continuation.resume(AdOutcome.SHOWN)
                    }

                    override fun onAdFailedToShowFullScreenContent(error: AdError) {
                        if (continuation.isActive) continuation.resume(AdOutcome.FAILED)
                    }
                }
                current.show(host)
            }
        }
    }
}
