package com.example.book.ui.base

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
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

    protected open val useLightStatusBarIcons: Boolean = false
    private var appliedLanguage: String = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applySavedLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appliedLanguage = LocaleHelper.getLanguage(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !useLightStatusBarIcons && !isNightMode
        controller.isAppearanceLightNavigationBars = !isNightMode
    }

    override fun onResume() {
        super.onResume()
        val currentLanguage = LocaleHelper.getLanguage(this)
        if (appliedLanguage.isNotEmpty() && appliedLanguage != currentLanguage) {
            appliedLanguage = currentLanguage
            recreate()
        }
    }

    fun recreateSmoothly(extraOverrides: (Intent.() -> Unit)? = null) {
        val restartIntent = Intent(intent).apply {
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            extraOverrides?.invoke(this)
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        startActivity(restartIntent)
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    protected fun applySystemBarInsets(
        topView: View? = null,
        bottomView: View? = null
    ) {
        val actualTopView = if (topView?.parent is com.google.android.material.appbar.AppBarLayout) {
            topView.parent as View
        } else {
            topView
        }
        val initialTop = actualTopView?.paddingTop ?: 0
        val initialTopHeight = actualTopView?.layoutParams?.height ?: -1
        val initialBottom = bottomView?.paddingBottom ?: 0

        val target = actualTopView ?: bottomView ?: window.decorView
        ViewCompat.setOnApplyWindowInsetsListener(target) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            actualTopView?.let { tv ->
                if (initialTopHeight > 0 && tv.layoutParams != null) {
                    tv.layoutParams = tv.layoutParams.apply {
                        height = initialTopHeight + bars.top
                    }
                }
                tv.updatePadding(top = initialTop + bars.top)
            }
            bottomView?.updatePadding(bottom = initialBottom + bars.bottom)
            insets
        }
    }
}
