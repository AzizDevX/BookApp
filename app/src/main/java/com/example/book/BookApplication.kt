package com.example.book

import android.app.Application
import com.example.book.util.ThemeHelper

class BookApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ThemeHelper.applySavedTheme(this)
    }
}
