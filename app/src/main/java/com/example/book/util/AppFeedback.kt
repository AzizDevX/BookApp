package com.example.book.util

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import com.example.book.R
import com.google.android.material.snackbar.Snackbar

/**
 * Clean, modern in-app feedback (styled floating Snackbars) replacing raw system Toasts.
 */
object AppFeedback {

    fun showSuccess(anchorView: View, message: String) {
        show(anchorView, message, R.color.colorSuccess, Snackbar.LENGTH_SHORT)
    }

    fun showError(anchorView: View, message: String) {
        show(anchorView, message, R.color.colorError, Snackbar.LENGTH_LONG)
    }

    fun showInfo(anchorView: View, message: String) {
        show(anchorView, message, R.color.colorPrimary, Snackbar.LENGTH_SHORT)
    }

    fun showSuccess(activity: Activity, message: String) {
        val root = activity.findViewById<View>(android.R.id.content) ?: return
        showSuccess(root, message)
    }

    fun showError(activity: Activity, message: String) {
        val root = activity.findViewById<View>(android.R.id.content) ?: return
        showError(root, message)
    }

    fun showInfo(activity: Activity, message: String) {
        val root = activity.findViewById<View>(android.R.id.content) ?: return
        showInfo(root, message)
    }

    private fun show(view: View, message: String, colorRes: Int, duration: Int) {
        if (message.isBlank()) return
        val snackbar = Snackbar.make(view, message, duration)
        val snackbarView = snackbar.view
        snackbarView.setBackgroundColor(ContextCompat.getColor(view.context, colorRes))
        snackbar.setTextColor(ContextCompat.getColor(view.context, R.color.colorWhite))
        snackbar.setTextMaxLines(3)

        val params = snackbarView.layoutParams
        if (params is ViewGroup.MarginLayoutParams) {
            val margin = (16 * view.resources.displayMetrics.density).toInt()
            params.setMargins(margin, margin, margin, margin)
            snackbarView.layoutParams = params
        }
        snackbar.show()
    }
}
