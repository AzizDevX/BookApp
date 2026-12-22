package com.example.book.ui.auth

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.lifecycleScope
import com.example.book.MainActivity
import com.example.book.ui.admin.AdminDashboardActivity
import com.example.book.data.local.AppDatabase
import com.example.book.databinding.ActivitySplashBinding
import com.example.book.ui.base.BaseActivity
import com.example.book.util.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@SuppressLint("CustomSplashScreen")
class SplashActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private val navigateRunnable = Runnable {
        val sessionManager = SessionManager(this)
        val destination = when {
            sessionManager.isAdminSession() -> AdminDashboardActivity::class.java
            sessionManager.isLoggedIn() -> MainActivity::class.java
            else -> LoginActivity::class.java
        }
        startActivity(Intent(this, destination))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.layoutSplash, bottomView = binding.layoutSplash)

        // Pre-warm Room DB on IO thread during splash so first screen opens immediately
        lifecycleScope.launch(Dispatchers.IO) {
            AppDatabase.getInstance(applicationContext).openHelper.writableDatabase
        }

        handler.postDelayed(navigateRunnable, SPLASH_DELAY_MS)
    }

    override fun onDestroy() {
        handler.removeCallbacks(navigateRunnable)
        super.onDestroy()
    }

    companion object {
        private const val SPLASH_DELAY_MS = 350L
    }
}
