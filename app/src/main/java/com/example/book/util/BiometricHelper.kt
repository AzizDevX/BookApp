package com.example.book.util

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt

/**
 * Provides device-wide biometric authentication compatibility across all Android phones
 * (Face Unlock / BIOMETRIC_WEAK, Fingerprint / BIOMETRIC_STRONG, and Device Credential fallback).
 */
object BiometricHelper {

    enum class AuthMode {
        BIOMETRIC_ONLY,
        DEVICE_CREDENTIAL_FALLBACK,
        UNAVAILABLE
    }

    fun getAuthMode(context: Context): AuthMode {
        val biometricManager = BiometricManager.from(context)
        val biometricOnly = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        if (biometricManager.canAuthenticate(biometricOnly) == BiometricManager.BIOMETRIC_SUCCESS) {
            return AuthMode.BIOMETRIC_ONLY
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val withCredential = biometricOnly or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            if (biometricManager.canAuthenticate(withCredential) == BiometricManager.BIOMETRIC_SUCCESS) {
                return AuthMode.DEVICE_CREDENTIAL_FALLBACK
            }
        } else {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km?.isDeviceSecure == true) {
                return AuthMode.DEVICE_CREDENTIAL_FALLBACK
            }
        }
        return AuthMode.UNAVAILABLE
    }

    @Suppress("DEPRECATION")
    fun buildPromptInfo(
        title: String,
        subtitle: String,
        cancelText: String,
        mode: AuthMode
    ): BiometricPrompt.PromptInfo {
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        when (mode) {
            AuthMode.BIOMETRIC_ONLY -> {
                builder.setNegativeButtonText(cancelText)
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
            }
            AuthMode.DEVICE_CREDENTIAL_FALLBACK -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    builder.setDeviceCredentialAllowed(true)
                }
            }
            AuthMode.UNAVAILABLE -> Unit
        }
        return builder.build()
    }
}
