package dev.sushnt.splurge.security

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Fingerprint (or screen lock) for opening Splurge.
 * Uses the phone's own prompt, so Splurge never sees your fingerprint or PIN.
 */
object AppLock {

    /** How long you can be away (e.g. paying in Google Pay) before it locks again. */
    const val GRACE_MS = 30_000L

    // Fingerprint with PIN/pattern as a fallback. Android 10 and older can't offer
    // both in one prompt with these flags, so there it's fingerprint with a Cancel button.
    private val authenticators =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK

    /** Null if the lock can be used, otherwise a short reason to show the user. */
    fun unavailableReason(context: Context): String? =
        when (BiometricManager.from(context).canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> null
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                "Add a fingerprint or screen lock in your phone's settings first"
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                "This phone doesn't have a fingerprint sensor Splurge can use"
            else -> "App lock isn't available on this phone right now"
        }

    /**
     * Shows the phone's fingerprint sheet.
     * [onError] gets a message only for real failures; a plain cancel passes null.
     */
    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String?) -> Unit = {},
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

                override fun onAuthenticationError(code: Int, msg: CharSequence) {
                    val cancelled = code == BiometricPrompt.ERROR_USER_CANCELED ||
                        code == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        code == BiometricPrompt.ERROR_CANCELED
                    onError(if (cancelled) null else msg.toString())
                }
                // A finger that doesn't match: the sheet stays open and says so itself.
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .apply { if (authenticators and DEVICE_CREDENTIAL == 0) setNegativeButtonText("Cancel") }
            .build()
        prompt.authenticate(info)
    }
}

/** Finds the activity behind a Compose context. */
fun Context.findFragmentActivity(): FragmentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is FragmentActivity) return c
        c = c.baseContext
    }
    return null
}
