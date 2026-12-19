package com.example.amoledgallery.data.vault

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/**
 * Unlocking the locked folder with the system's own prompt (framework BiometricPrompt, no library): fingerprint
 * or face where it counts as strong, or the phone's PIN, pattern or password.
 */
object LockedFolderAuth {

    /** True when the phone has a screen lock, which the locked folder needs. */
    fun canUnlock(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getSystemService(BiometricManager::class.java)?.canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        }

    /** Shows the prompt; [onResult] gets true once the user is confirmed, false if they cancel or it fails. */
    fun prompt(context: Context, title: String, subtitle: String, onResult: (Boolean) -> Unit): CancellationSignal {
        val signal = CancellationSignal()
        val prompt = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setSubtitle(subtitle)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setAllowedAuthenticators(AUTHENTICATORS)
                } else {
                    @Suppress("DEPRECATION")
                    setDeviceCredentialAllowed(true)
                }
            }
            .build()
        prompt.authenticate(signal, context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
        })
        return signal
    }

    // Only read on Android 11+ (the Android 10 path uses setDeviceCredentialAllowed instead).
    @android.annotation.SuppressLint("InlinedApi")
    private const val AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
}
