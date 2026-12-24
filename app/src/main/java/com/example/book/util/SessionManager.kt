package com.example.book.util

import android.content.Context
import android.content.SharedPreferences
import com.example.book.model.User

/**
 * Manages user session cache, authentication state, and explicitly linked biometric account.
 */
class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveUserSession(user: User, enableBiometric: Boolean = user.isBiometricEnabled) {
        prefs.edit().apply {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putBoolean(KEY_IS_ADMIN, false)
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
            if (enableBiometric && user.id.isNotBlank()) {
                putString(KEY_BIO_LINKED_USER_ID, user.id)
                putString(KEY_BIO_LINKED_EMAIL, user.email)
            }
            apply()
        }
    }

    fun saveAdminSession() {
        prefs.edit().apply {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putBoolean(KEY_IS_ADMIN, true)
            putString(KEY_USER_ID, "")
            putString(KEY_FULL_NAME, "BookApp Admin")
            putString(KEY_EMAIL, AdminCredentials.EMAIL)
            putString(KEY_PHONE, "")
            putString(KEY_PROFILE_IMAGE, "")
            putString(KEY_PROFILE_PUBLIC_ID, "")
            putString(KEY_PROFILE_DELETE_TOKEN, "")
            putString(KEY_GENDER, "")
            putString(KEY_DOB, "")
            putBoolean(KEY_GOOGLE_LINKED, false)
            putBoolean(KEY_BIOMETRIC_ENABLED, false)
            remove(KEY_BIO_LINKED_USER_ID)
            remove(KEY_BIO_LINKED_EMAIL)
            apply()
        }
    }

    fun linkBiometricAccount(user: User) {
        prefs.edit().apply {
            putBoolean(KEY_BIOMETRIC_ENABLED, true)
            putString(KEY_BIO_LINKED_USER_ID, user.id)
            putString(KEY_BIO_LINKED_EMAIL, user.email)
            apply()
        }
    }

    fun unlinkBiometric() {
        prefs.edit().apply {
            putBoolean(KEY_BIOMETRIC_ENABLED, false)
            remove(KEY_BIO_LINKED_USER_ID)
            remove(KEY_BIO_LINKED_EMAIL)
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

    fun isAdminSession(): Boolean = prefs.getBoolean(KEY_IS_ADMIN, false)

    fun canUseBiometricLogin(): Boolean {
        val linkedId = prefs.getString(KEY_BIO_LINKED_USER_ID, null)
        return !linkedId.isNullOrBlank() && prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
    }

    fun getLinkedBiometricUserId(): String? = prefs.getString(KEY_BIO_LINKED_USER_ID, null)

    fun getLinkedBiometricEmail(): String? = prefs.getString(KEY_BIO_LINKED_EMAIL, null)

    fun restoreBiometricSession(): User? {
        if (!canUseBiometricLogin()) return null
        val user = getCurrentUser()
        if (user.id.isBlank()) return null
        saveUserSession(user, enableBiometric = true)
        return user
    }

    fun isAdminBiometricEnabled(): Boolean = prefs.getBoolean(KEY_ADMIN_BIOMETRIC_ENABLED, false)

    fun setAdminBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADMIN_BIOMETRIC_ENABLED, enabled).apply()
    }

    fun logout() {
        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .putBoolean(KEY_IS_ADMIN, false)
            .apply()
    }

    fun clearSessionOnAccountDeleted() {
        prefs.edit().apply {
            remove(KEY_IS_LOGGED_IN)
            remove(KEY_IS_ADMIN)
            remove(KEY_USER_ID)
            remove(KEY_FULL_NAME)
            remove(KEY_EMAIL)
            remove(KEY_PHONE)
            remove(KEY_PROFILE_IMAGE)
            remove(KEY_PROFILE_PUBLIC_ID)
            remove(KEY_PROFILE_DELETE_TOKEN)
            remove(KEY_GENDER)
            remove(KEY_DOB)
            remove(KEY_GOOGLE_LINKED)
            remove(KEY_BIOMETRIC_ENABLED)
            remove(KEY_BIO_LINKED_USER_ID)
            remove(KEY_BIO_LINKED_EMAIL)
            apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "bookapp_session"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_IS_ADMIN = "is_admin"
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
        private const val KEY_BIO_LINKED_USER_ID = "bio_linked_user_id"
        private const val KEY_BIO_LINKED_EMAIL = "bio_linked_email"
        private const val KEY_ADMIN_BIOMETRIC_ENABLED = "admin_biometric_enabled"
    }
}
