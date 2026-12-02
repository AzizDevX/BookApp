package com.example.book.util

import android.content.Context
import android.content.SharedPreferences
import com.example.book.model.User

/**
 * Manages user session cache, authentication state, and biometric login preference.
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
            putString(KEY_PROFILE_PUBLIC_ID, user.profileImagePublicId)
            putString(KEY_PROFILE_DELETE_TOKEN, user.profileImageDeleteToken)
            putString(KEY_GENDER, user.gender)
            putString(KEY_DOB, user.dateOfBirth)
            putBoolean(KEY_GOOGLE_LINKED, user.isGoogleLinked)
            putBoolean(KEY_BIOMETRIC_ENABLED, enableBiometric)
            apply()
        }
    }

    fun getCurrentUser(): User {
        return User(
            id = prefs.getString(KEY_USER_ID, "") ?: "",
            fullName = prefs.getString(KEY_FULL_NAME, "") ?: "",
            email = prefs.getString(KEY_EMAIL, "") ?: "",
            phone = prefs.getString(KEY_PHONE, "") ?: "",
            profileImageUrl = prefs.getString(KEY_PROFILE_IMAGE, "") ?: "",
            profileImagePublicId = prefs.getString(KEY_PROFILE_PUBLIC_ID, "") ?: "",
            profileImageDeleteToken = prefs.getString(KEY_PROFILE_DELETE_TOKEN, "") ?: "",
            gender = prefs.getString(KEY_GENDER, "") ?: "",
            dateOfBirth = prefs.getString(KEY_DOB, "") ?: "",
            isGoogleLinked = prefs.getBoolean(KEY_GOOGLE_LINKED, false),
            isBiometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
        )
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun canUseBiometricLogin(): Boolean {
        val hasSavedUser = !prefs.getString(KEY_EMAIL, null).isNullOrEmpty()
        return hasSavedUser && prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true)
    }

    fun restoreBiometricSession(): User? {
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val user = getCurrentUser().copy(email = email)
        saveUserSession(user, enableBiometric = true)
        return user
    }

    fun logout() {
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
        private const val KEY_PROFILE_PUBLIC_ID = "profile_public_id"
        private const val KEY_PROFILE_DELETE_TOKEN = "profile_delete_token"
        private const val KEY_GENDER = "gender"
        private const val KEY_DOB = "dob"
        private const val KEY_GOOGLE_LINKED = "google_linked"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
    }
}
