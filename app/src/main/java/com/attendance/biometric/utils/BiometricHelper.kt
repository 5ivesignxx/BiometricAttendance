package com.attendance.biometric.utils

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object BiometricHelper {

    enum class Availability { READY, NONE_ENROLLED, UNAVAILABLE }

    data class AuthConfig(val availability: Availability)

    fun getAuthConfig(context: Context) = AuthConfig(getAvailability(context))

    fun getAvailability(context: Context): Availability {
        val mgr = BiometricManager.from(context)
        // Try biometric-only first (shows face prompt on supported phones)
        // Then fall back to device credential check
        val bioResult = mgr.canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK)
        val credResult = mgr.canAuthenticate(DEVICE_CREDENTIAL)
        return when {
            bioResult  == BiometricManager.BIOMETRIC_SUCCESS -> Availability.READY
            credResult == BiometricManager.BIOMETRIC_SUCCESS -> Availability.READY
            bioResult  == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ||
            credResult == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> Availability.NONE_ENROLLED
            else -> Availability.UNAVAILABLE
        }
    }

    fun isAuthAvailable(context: Context) =
        getAvailability(context) == Availability.READY

    /**
     * Strategy for phones where face unlock does NOT appear in BiometricPrompt:
     *
     * 1. Try BIOMETRIC_STRONG | BIOMETRIC_WEAK first → shows face/fingerprint prompt
     *    on phones where manufacturer registered face as a proper biometric.
     *
     * 2. If that returns BIOMETRIC_ERROR_NONE_ENROLLED or NO_HARDWARE (meaning the
     *    phone's face is a convenience unlock, not a registered biometric), fall back
     *    to DEVICE_CREDENTIAL → shows the lock screen (which auto-scans face first
     *    on most phones before asking for PIN).
     *
     * This two-step approach gives face-unlock phones the best possible experience.
     */
    fun showBiometricPrompt(
        activity:  FragmentActivity,
        title:     String,
        subtitle:  String,
        onSuccess: () -> Unit,
        onError:   (String) -> Unit,
        onFailure: () -> Unit
    ) {
        when (getAvailability(activity)) {
            Availability.UNAVAILABLE -> {
                onError(
                    "No screen lock set up on this device.\n\n" +
                    "Please go to Settings → Security → Screen Lock, " +
                    "set a PIN, then enroll your face."
                )
                return
            }
            Availability.NONE_ENROLLED -> {
                onError(
                    "No face or fingerprint enrolled.\n\n" +
                    "Please go to Settings → Security → Face / Fingerprint " +
                    "and enroll your biometric, then try again."
                )
                return
            }
            Availability.READY -> { /* proceed */ }
        }

        val mgr = BiometricManager.from(activity)
        val bioAvailable = mgr.canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK) ==
                           BiometricManager.BIOMETRIC_SUCCESS

        if (bioAvailable) {
            // Phone has registered biometric (fingerprint or proper face scan)
            // Show biometric-only prompt — no DEVICE_CREDENTIAL so face appears directly
            showPromptBiometricOnly(activity, title, subtitle, onSuccess, onError, onFailure)
        } else {
            // Phone face unlock is a convenience credential, not a registered biometric
            // Use DEVICE_CREDENTIAL — Android will attempt face scan before PIN
            showPromptCredentialOnly(activity, title, subtitle, onSuccess, onError)
        }
    }

    // ── Prompt type 1: fingerprint / proper face biometric ────────────────────

    private fun showPromptBiometricOnly(
        activity:  FragmentActivity,
        title:     String,
        subtitle:  String,
        onSuccess: () -> Unit,
        onError:   (String) -> Unit,
        onFailure: () -> Unit
    ) {
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK)
            .setNegativeButtonText("Use Password Instead")
            .build()

        BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
                override fun onAuthenticationError(code: Int, msg: CharSequence) {
                    when (code) {
                        // User tapped "Use Password Instead" — show credential prompt
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON ->
                            showPromptCredentialOnly(activity, title, subtitle, onSuccess, onError)
                        // User cancelled — silent
                        BiometricPrompt.ERROR_USER_CANCELED -> { }
                        else -> onError(msg.toString())
                    }
                }
                override fun onAuthenticationFailed() { onFailure() }
            }
        ).authenticate(promptInfo)
    }

    // ── Prompt type 2: device credential (PIN/pattern/password + face auto-scan) ─

    private fun showPromptCredentialOnly(
        activity:  FragmentActivity,
        title:     String,
        subtitle:  String,
        onSuccess: () -> Unit,
        onError:   (String) -> Unit
    ) {
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setDescription(
                "Your phone will scan your face automatically.\n" +
                "If face scan fails, enter your screen lock PIN/password."
            )
            .setAllowedAuthenticators(DEVICE_CREDENTIAL)
            // Must NOT set negative button when using DEVICE_CREDENTIAL alone
            .build()

        BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
                override fun onAuthenticationError(code: Int, msg: CharSequence) {
                    if (code != BiometricPrompt.ERROR_USER_CANCELED &&
                        code != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        onError(msg.toString())
                    }
                }
                override fun onAuthenticationFailed() { /* face didn't match, prompt retries */ }
            }
        ).authenticate(promptInfo)
    }
}
