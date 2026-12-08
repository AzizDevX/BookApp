package com.example.book.util

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleHelper {
    private const val PREFS_NAME = "app_settings"
    private const val KEY_LANG = "selected_language"
    @Volatile
    private var cachedLang: String? = null

    fun setLocale(context: Context, languageCode: String): Context {
        cachedLang = languageCode
        persistLanguage(context, languageCode)
        return updateResources(context, languageCode)
    }

    fun applySavedLocale(context: Context): Context {
        val lang = getLanguage(context)
        return updateResources(context, lang)
    }

    fun getLanguage(context: Context): String {
        cachedLang?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val resolved = prefs.getString(KEY_LANG, null)
            ?: if (Locale.getDefault().language == "fr") "fr" else "en"
        cachedLang = resolved
        return resolved
    }

    private fun persistLanguage(context: Context, languageCode: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANG, languageCode).apply()
    }

    private fun updateResources(context: Context, languageCode: String): Context {
        val locale = Locale.forLanguageTag(languageCode)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
