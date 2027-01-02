package com.phoneagent.app.safety

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Lightweight native Android Biometric / Device Credential confirmation helper (v4.2).
 * Works directly with ComponentActivity without requiring FragmentActivity or extra dependencies.
 */
object BiometricAuthHelper {

    fun isDeviceAuthAvailable(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isDeviceSecure == true) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bm = context.getSystemService(BiometricManager::class.java)
            val status = bm?.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            return status == BiometricManager.BIOMETRIC_SUCCESS
        }
        return false
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        cancelLabel: String,
        onAuthenticated: () -> Unit,
        onCancelled: () -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !isDeviceAuthAvailable(context)) {
            // Graceful fallback when device has no biometric/PIN lock configured
            onAuthenticated()
            return
        }

        runCatching {
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setNegativeButton(
                    cancelLabel,
                    ContextCompat.getMainExecutor(context)
                ) { _, _ -> onCancelled() }
            }

            val prompt = builder.build()
            val signal = CancellationSignal()
            prompt.authenticate(
                signal,
                ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onAuthenticated()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        onCancelled()
                    }
                }
            )
        }.onFailure {
            // Fail-closed: an unexpected prompt error must never grant access.
            onCancelled()
        }
    }
}
