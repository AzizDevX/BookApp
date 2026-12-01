package com.example.book.ui.base

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import com.example.book.util.LocaleHelper

/**
 * Base activity that ensures the selected language (EN / FR) is applied on every screen.
 */
open class BaseActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        val lang = LocaleHelper.getLanguage(newBase)
        super.attachBaseContext(LocaleHelper.setLocale(newBase, lang))
    }
}
