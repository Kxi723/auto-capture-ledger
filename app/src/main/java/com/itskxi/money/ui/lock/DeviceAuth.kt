package com.itskxi.money.ui.lock

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import com.itskxi.money.R

/** Fingerprint or face, or the phone's own PIN, pattern or password. */
private const val ALLOWED = Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL

/** Asks the phone who is holding it. The app never sees a fingerprint or PIN, only yes or no. */
object DeviceAuth {
    /** False when the phone has no screen lock at all, so there is nothing to ask for. */
    fun isAvailable(context: Context): Boolean =
        context.getSystemService(BiometricManager::class.java)?.canAuthenticate(ALLOWED) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Shows the system prompt.
     *
     * @param context an Activity.
     * @param onSuccess called on the main thread once the owner is confirmed. Cancelling calls nothing.
     * @return cancels the prompt when it is no longer needed.
     */
    fun ask(context: Context, title: String, onSuccess: () -> Unit): CancellationSignal {
        val cancel = CancellationSignal()
        BiometricPrompt.Builder(context)
            .setTitle(title)
            .setSubtitle(context.getString(R.string.lock_prompt_subtitle))
            .setAllowedAuthenticators(ALLOWED)
            .build()
            .authenticate(
                cancel,
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onSuccess()
                },
            )
        return cancel
    }
}
