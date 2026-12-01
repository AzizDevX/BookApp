package com.example.book.util

import android.content.Context
import android.content.SharedPreferences
import com.example.book.model.User

/**
 * Manages user session, authentication state, and biometric login preference.
 * Designed so it can be easily backed by Firebase Auth or a REST API token later.
 */
class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveUserSession(user: User, enableBiometric: Boolean = true) {
        prefs.edit().apply {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putString(KEY_USER_ID, user.id)
            putString(KEY_FULL_NAME, user.fullName)
            putString(KEY_EMAIL, user.email)
            putString(KEY_PHONE, user.phone)
            putString(KEY_PROFILE_IMAGE, user.profileImageUrl)
            putBoolean(KEY_GOOGLE_LINKED, user.isGoogleLinked)
            putBoolean(KEY_BIOMETRIC_ENABLED, enableBiometric)
            apply()
        }
    }

    /**
     * Registers a local account for offline/demo testing before backend integration.
     */
    fun registerLocalAccount(fullName: String, email: String, phone: String, password: String): User {
        val normalizedEmail = email.trim().lowercase()
        val user = User(
            id = "usr_${System.currentTimeMillis()}",
            fullName = fullName.trim(),
            email = normalizedEmail,
            phone = phone.trim(),
            isGoogleLinked = false,
            isBiometricEnabled = true
        )
        prefs.edit().apply {
            putString(KEY_SAVED_EMAIL, normalizedEmail)
            putString(KEY_SAVED_PASSWORD, password)
            putString(KEY_SAVED_NAME, user.fullName)
            putString(KEY_SAVED_PHONE, user.phone)
            apply()
        }
        saveUserSession(user, enableBiometric = true)
        return user
    }

    /**
     * Validates credentials against the saved account (or allows a demo login if none registered yet).
     * Replace this method body with your Firebase/API call when integrating the backend.
     */
    fun loginWithEmail(email: String, password: String): User? {
        val normalizedEmail = email.trim().lowercase()
        val savedEmail = prefs.getString(KEY_SAVED_EMAIL, null)
        val savedPass = prefs.getString(KEY_SAVED_PASSWORD, null)

        // If user already registered locally, verify credentials
        if (savedEmail != null && savedPass != null) {
            if (normalizedEmail == savedEmail && password == savedPass) {
                val user = User(
                    id = prefs.getString(KEY_USER_ID, "usr_local") ?: "usr_local",
                    fullName = prefs.getString(KEY_SAVED_NAME, "BookApp User") ?: "BookApp User",
                    email = savedEmail,
                    phone = prefs.getString(KEY_SAVED_PHONE, "") ?: "",
                    isBiometricEnabled = true
                )
                saveUserSession(user, enableBiometric = true)
                return user
            }
            return null
        }

        // First-time demo login (no account registered yet)
        val fallbackName = normalizedEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
        val user = User(
            id = "usr_demo",
            fullName = fallbackName,
            email = normalizedEmail,
            isBiometricEnabled = true
        )
        prefs.edit().apply {
            putString(KEY_SAVED_EMAIL, normalizedEmail)
            putString(KEY_SAVED_PASSWORD, password)
            putString(KEY_SAVED_NAME, fallbackName)
            apply()
        }
        saveUserSession(user, enableBiometric = true)
        return user
    }

    fun getCurrentUser(): User {
        return User(
            id = prefs.getString(KEY_USER_ID, "") ?: "",
            fullName = prefs.getString(KEY_FULL_NAME, "") ?: "",
            email = prefs.getString(KEY_EMAIL, "") ?: "",
            phone = prefs.getString(KEY_PHONE, "") ?: "",
            profileImageUrl = prefs.getString(KEY_PROFILE_IMAGE, "") ?: "",
            isGoogleLinked = prefs.getBoolean(KEY_GOOGLE_LINKED, false),
            isBiometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
        )
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun canUseBiometricLogin(): Boolean {
        val hasSavedUser = !prefs.getString(KEY_EMAIL, null).isNullOrEmpty() ||
            !prefs.getString(KEY_SAVED_EMAIL, null).isNullOrEmpty()
        return hasSavedUser && prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true)
    }

    fun restoreBiometricSession(): User? {
        val email = prefs.getString(KEY_EMAIL, null) ?: prefs.getString(KEY_SAVED_EMAIL, null) ?: return null
        val name = prefs.getString(KEY_FULL_NAME, null) ?: prefs.getString(KEY_SAVED_NAME, "BookApp User") ?: "BookApp User"
        val phone = prefs.getString(KEY_PHONE, null) ?: prefs.getString(KEY_SAVED_PHONE, "") ?: ""
        val user = User(
            id = prefs.getString(KEY_USER_ID, "usr_bio") ?: "usr_bio",
            fullName = name,
            email = email,
            phone = phone,
            isBiometricEnabled = true
        )
        saveUserSession(user, enableBiometric = true)
        return user
    }

    fun logout() {
        // Keep saved email/biometric preference so Face ID can still sign back in
        prefs.edit().putBoolean(KEY_IS_LOGGED_IN, false).apply()
    }

    companion object {
        private const val PREFS_NAME = "bookapp_session"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_FULL_NAME = "full_name"
        private const val KEY_EMAIL = "email"
        private const val KEY_PHONE = "phone"
        private const val KEY_PROFILE_IMAGE = "profile_image"
        private const val KEY_GOOGLE_LINKED = "google_linked"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"

        private const val KEY_SAVED_EMAIL = "saved_email"
        private const val KEY_SAVED_PASSWORD = "saved_password"
        private const val KEY_SAVED_NAME = "saved_name"
        private const val KEY_SAVED_PHONE = "saved_phone"
    }
}
