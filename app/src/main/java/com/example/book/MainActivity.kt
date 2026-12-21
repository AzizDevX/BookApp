package com.example.book

import android.content.Intent
import android.os.Bundle
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.example.book.databinding.ActivityMainBinding
import com.example.book.ui.base.BaseActivity

class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    private val fastTabNavOptions by lazy {
        NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setRestoreState(true)
            .setEnterAnim(R.anim.fast_fade_in)
            .setExitAnim(R.anim.fast_fade_out)
            .setPopEnterAnim(R.anim.fast_fade_in)
            .setPopExitAnim(R.anim.fast_fade_out)
            .setPopUpTo(
                navController.graph.startDestinationId,
                inclusive = false,
                saveState = true
            )
            .build()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.navHostFragment, bottomView = binding.bottomNavigation)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController

        binding.bottomNavigation.setupWithNavController(navController)

        // Fast, state-preserving tab switching with a crisp 90ms fade
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (navController.currentDestination?.id == item.itemId) {
                return@setOnItemSelectedListener true
            }
            try {
                navController.navigate(item.itemId, null, fastTabNavOptions)
                true
            } catch (_: IllegalArgumentException) {
                false
            }
        }

        binding.bottomNavigation.setOnItemReselectedListener { item ->
            navController.popBackStack(item.itemId, inclusive = false)
        }

        val initialTab = intent.getIntExtra(EXTRA_SELECTED_TAB, 0)
        if (initialTab != 0 && savedInstanceState == null) {
            binding.bottomNavigation.selectedItemId = initialTab
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val targetTab = intent.getIntExtra(EXTRA_SELECTED_TAB, 0)
        if (targetTab != 0) {
            switchTab(targetTab)
        }
    }

    /**
     * Switches the active BottomNavigationView tab cleanly without pushing onto the current tab's stack.
     */
    fun switchTab(tabId: Int) {
        if (binding.bottomNavigation.selectedItemId != tabId) {
            binding.bottomNavigation.selectedItemId = tabId
        }
    }

    companion object {
        const val EXTRA_SELECTED_TAB = "extra_selected_tab"
    }
}
