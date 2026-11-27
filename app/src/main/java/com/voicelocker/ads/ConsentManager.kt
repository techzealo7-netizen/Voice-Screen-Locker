package com.voicelocker.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import com.voicelocker.app.BuildConfig
import java.util.concurrent.atomic.AtomicBoolean

object ConsentManager {
    private const val TAG = "ADSMANAGER"
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Helper to check if ads can be requested based on UMP consent status.
     * Returns true if consent is obtained or not required.
     */
    fun canRequestAds(context: Context): Boolean {
        return try {
            UserMessagingPlatform.getConsentInformation(context).canRequestAds()
        } catch (e: Exception) {
            Log.e(TAG, "[consent] Error checking canRequestAds: ${e.message}")
            false
        }
    }

    /**
     * Checks if the privacy options button is required under GDPR regulations.
     */
    fun isPrivacyOptionsRequired(context: Context): Boolean {
        return try {
            val consentInformation = UserMessagingPlatform.getConsentInformation(context)
            consentInformation.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        } catch (e: Exception) {
            Log.e(TAG, "[consent] Error checking isPrivacyOptionsRequired: ${e.message}")
            false
        }
    }

    /**
     * Gathers user consent by requesting consent info update and presenting the
     * UMP consent form if required (e.g. for users in the EEA/UK).
     *
     * Once consent is gathered (or skipped / on error), [onConsentGathered] is invoked
     * on the main thread with whether ads can now be requested.
     */
    fun gatherConsent(
        activity: Activity,
        onConsentGathered: (canRequestAds: Boolean) -> Unit
    ) {
        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
        val hasCompleted = AtomicBoolean(false)

        fun completeSafely(canRequest: Boolean) {
            if (hasCompleted.compareAndSet(false, true)) {
                mainHandler.post {
                    onConsentGathered(canRequest)
                }
            }
        }

        if (activity.isFinishing || activity.isDestroyed) {
            Log.w(TAG, "[consent] Host activity is finishing or destroyed — skipping consent gather")
            completeSafely(consentInformation.canRequestAds())
            return
        }

        val paramsBuilder = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)

        if (BuildConfig.DEBUG) {
            val debugSettings = ConsentDebugSettings.Builder(activity)
                // Set EEA geography for local testing if needed:
                // .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
                .build()
            paramsBuilder.setConsentDebugSettings(debugSettings)
        }

        val params = paramsBuilder.build()
        Log.d(TAG, "[consent] Requesting UMP consent info update...")

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                Log.d(
                    TAG,
                    "[consent] UMP consent info updated successfully. Form available: ${consentInformation.isConsentFormAvailable}, status: ${consentInformation.consentStatus}"
                )

                if (activity.isFinishing || activity.isDestroyed) {
                    completeSafely(consentInformation.canRequestAds())
                    return@requestConsentInfoUpdate
                }

                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError: FormError? ->
                    if (formError != null) {
                        Log.w(
                            TAG,
                            "[consent] Consent form dismissed with error: ${formError.errorCode} - ${formError.message}"
                        )
                    } else {
                        Log.d(TAG, "[consent] Consent form completed / not required")
                    }

                    val canRequest = consentInformation.canRequestAds()
                    Log.d(TAG, "[consent] Final canRequestAds = $canRequest")
                    completeSafely(canRequest)
                }
            },
            { formError: FormError ->
                Log.e(
                    TAG,
                    "[consent] Failed to update consent info: ${formError.errorCode} - ${formError.message}"
                )
                val canRequest = consentInformation.canRequestAds()
                Log.d(TAG, "[consent] Fallback canRequestAds = $canRequest")
                completeSafely(canRequest)
            }
        )
    }

    /**
     * Shows the privacy options form allowing users to review or revoke consent anytime.
     */
    fun showPrivacyOptionsForm(
        activity: Activity,
        onDismissed: ((FormError?) -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            Log.w(TAG, "[consent] Cannot show privacy options: Activity finishing or destroyed")
            return
        }

        Log.d(TAG, "[consent] Showing privacy options form...")
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError: FormError? ->
            if (formError != null) {
                Log.w(
                    TAG,
                    "[consent] Privacy options form error: ${formError.errorCode} - ${formError.message}"
                )
            } else {
                Log.d(TAG, "[consent] Privacy options form dismissed successfully")
            }
            mainHandler.post {
                onDismissed?.invoke(formError)
            }
        }
    }

    /**
     * Resets consent state (useful for debugging/testing).
     */
    fun reset(context: Context) {
        try {
            UserMessagingPlatform.getConsentInformation(context).reset()
            Log.d(TAG, "[consent] Consent state reset successfully")
        } catch (e: Exception) {
            Log.e(TAG, "[consent] Error resetting consent: ${e.message}")
        }
    }
}

