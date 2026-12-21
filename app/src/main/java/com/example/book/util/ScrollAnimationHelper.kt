package com.example.book.util

import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView

/**
 * Lightweight, 60fps scroll motion helpers for NestedScrollView and RecyclerView.
 */
object ScrollAnimationHelper {

    private val decelerate = DecelerateInterpolator(1.3f)

    /**
     * Lightweight translation-only header parallax (avoids scale/layer thrashing).
     */
    fun attachHeaderParallax(scrollView: NestedScrollView, headerView: View) {
        scrollView.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ ->
                headerView.translationY = scrollY * 0.12f
            }
        )
    }

    fun attachScrollReveal(scrollView: NestedScrollView) {
        scrollView.isSmoothScrollingEnabled = true
    }

    /**
     * Fast (110ms) directional item motion when scrolling RecyclerViews up or down.
     */
    fun attachRecyclerViewScrollAnimation(recyclerView: RecyclerView) {
        if (!recyclerView.isNestedScrollingEnabled) return
        var lastDirection = 1
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dy != 0) {
                    lastDirection = if (dy > 0) 1 else -1
                }
            }
        })

        recyclerView.addOnChildAttachStateChangeListener(
            object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(view: View) {
                    if (recyclerView.scrollState == RecyclerView.SCROLL_STATE_IDLE) return
                    val shift = 10f * view.resources.displayMetrics.density * lastDirection
                    view.translationY = shift
                    view.animate()
                        .translationY(0f)
                        .setDuration(110L)
                        .setInterpolator(decelerate)
                        .withLayer()
                        .start()
                }

                override fun onChildViewDetachedFromWindow(view: View) {
                    view.animate().cancel()
                    view.translationY = 0f
                }
            }
        )
    }
}
