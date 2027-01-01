package com.ammar.aiscanner.ads

import android.app.Activity
import android.content.Context
import com.ammar.aiscanner.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob: consent first (Google UMP, required in the EEA/UK and some US states),
 * then banners and an occasional interstitial.
 */
object AdsManager {

    private val initialized = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)
    /** True once consent allows ads and the SDK is initialized. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    /** Show a "Privacy & ad choices" entry in Settings when true (UMP requirement). */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    private var savesSinceAd = 0
    private var lastInterstitialAt = 0L

    private const val SAVES_PER_INTERSTITIAL = 3
    private const val MIN_INTERSTITIAL_GAP_MS = 3 * 60_000L

    /**
     * Call from the Activity on start.
     * Shows the consent form only when Google says it's needed.
     */
    fun start(activity: Activity) {
        if (initialized.get()) return
        val info = UserMessagingPlatform.getConsentInformation(activity)
        info.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ ->
                    updatePrivacyFlag(info)
                    if (info.canRequestAds()) initialize(activity)
                }
            },
            { _ ->
                // Couldn't reach the consent service: use the previous session's consent if any.
                if (info.canRequestAds()) initialize(activity)
            }
        )
        // Consent from a previous session lets ads start without waiting for the network.
        if (info.canRequestAds()) initialize(activity)
    }

    private fun updatePrivacyFlag(info: ConsentInformation) {
        _privacyOptionsRequired.value =
            info.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun initialize(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        MobileAds.initialize(context.applicationContext) {
            _ready.value = true
            loadInterstitial(context.applicationContext)
        }
    }

    /** Lets the user change their ad consent (Settings → Privacy & ad choices). */
    fun showPrivacyOptions(activity: Activity, onDone: (String?) -> Unit = {}) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { err -> onDone(err?.message) }
    }

    fun request(): AdRequest = AdRequest.Builder().build()

    private fun loadInterstitial(context: Context) {
        if (!_ready.value || interstitial != null || loadingInterstitial) return
        loadingInterstitial = true
        InterstitialAd.load(context, BuildConfig.ADMOB_INTERSTITIAL_ID, request(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) {
                interstitial = ad
                loadingInterstitial = false
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                interstitial = null
                loadingInterstitial = false
            }
        })
    }

    /** After a document is saved: every 3rd save, at most once per 3 minutes. */
    fun onDocumentSaved(activity: Activity) {
        if (!_ready.value) return
        savesSinceAd++
        val now = System.currentTimeMillis()
        val ad = interstitial
        if (savesSinceAd < SAVES_PER_INTERSTITIAL || now - lastInterstitialAt < MIN_INTERSTITIAL_GAP_MS || ad == null) {
            loadInterstitial(activity.applicationContext)
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitial = null
                loadInterstitial(activity.applicationContext)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                interstitial = null
                loadInterstitial(activity.applicationContext)
            }
        }
        savesSinceAd = 0
        lastInterstitialAt = now
        ad.show(activity)
    }
}
