package com.example.book.ui.base

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import com.example.book.util.LocaleHelper

/**
 * Base activity handling saved EN/FR locale and smooth edge-to-edge system bars.
 */
open class BaseActivity : AppCompatActivity() {

    /**
     * Override to `true` on screens with a dark navy top header (e.g. Splash, Login, Register)
     * so status bar clock/notification icons render in white.
     */
    protected open val useLightStatusBarIcons: Boolean = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applySavedLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !useLightStatusBarIcons
        controller.isAppearanceLightNavigationBars = true
    }

    /**
     * Smoothly pads a top view below the status bar (clock/notch) and optionally pads
     * a bottom view above the gesture/navigation bar.
     */
    protected fun applySystemBarInsets(
        topView: View? = null,
        bottomView: View? = null
    ) {
        val initialTop = topView?.paddingTop ?: 0
        val initialBottom = bottomView?.paddingBottom ?: 0

        val target = topView ?: bottomView ?: window.decorView
        ViewCompat.setOnApplyWindowInsetsListener(target) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topView?.updatePadding(top = initialTop + bars.top)
            bottomView?.updatePadding(bottom = initialBottom + bars.bottom)
            insets
        }
    }
}
