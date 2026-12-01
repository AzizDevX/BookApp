package com.example.book

import android.app.Application
import com.example.book.util.LocaleHelper

class BookApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Initialize saved locale on app startup
        val lang = LocaleHelper.getLanguage(this)
        LocaleHelper.setLocale(this, lang)
    }
}
