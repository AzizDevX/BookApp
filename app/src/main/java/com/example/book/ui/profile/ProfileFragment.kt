package com.example.book.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.FragmentProfileBinding
import com.example.book.model.User
import com.example.book.ui.auth.LoginActivity
import com.example.book.ui.base.BaseActivity
import com.example.book.util.LocaleHelper
import com.example.book.util.ScrollAnimationHelper
import com.example.book.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!
    private lateinit var sessionManager: SessionManager
    private var lastLoadedAvatarUrl: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())
        bindUser(sessionManager.getCurrentUser())
        ScrollAnimationHelper.attachHeaderParallax(binding.scrollProfile, binding.layoutProfileHeader)

        val openEditProfile = View.OnClickListener {
            startActivity(Intent(requireContext(), EditProfileActivity::class.java))
        }
        binding.rowEditProfile.setOnClickListener(openEditProfile)
        binding.ivEditAvatar.setOnClickListener(openEditProfile)
        binding.ivAvatar.setOnClickListener(openEditProfile)

        val openOrders = View.OnClickListener {
            (activity as? MainActivity)?.switchTab(R.id.nav_orders)
        }
        binding.rowOrders.setOnClickListener(openOrders)
        binding.statOrders.setOnClickListener(openOrders)

        val openFavorites = View.OnClickListener {
            startActivity(Intent(requireContext(), WishlistActivity::class.java))
        }
        binding.rowFavorites.setOnClickListener(openFavorites)
        binding.statFavorites.setOnClickListener(openFavorites)

        binding.rowAddresses.setOnClickListener {
            startActivity(Intent(requireContext(), AddressesActivity::class.java))
        }

        binding.btnTopSettings.setOnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }

        binding.rowNotifications.setOnClickListener {
            startActivity(Intent(requireContext(), NotificationsActivity::class.java))
        }

        binding.rowLanguage.setOnClickListener {
            showLanguagePicker()
        }

        binding.rowHelp.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.lbl_help_support))
                .setMessage(getString(R.string.lbl_help_msg))
                .setPositiveButton(getString(R.string.lbl_ok), null)
                .show()
        }

        binding.tvCurrentLanguage.text = if (LocaleHelper.getLanguage(requireContext()) == "fr") {
            getString(R.string.lbl_french)
        } else {
            getString(R.string.lbl_english)
        }

        binding.btnLogout.setOnClickListener {
            sessionManager.logout()
            val intent = Intent(requireContext(), LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
        }

        val uid = sessionManager.getCurrentUser().id
        if (uid.isNotBlank()) {
            viewLifecycleOwner.lifecycleScope.launch {
                viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    launch {
                        BookAppRepository.observeFavorites(requireContext(), uid).collect { favorites ->
                            val countStr = favorites.size.toString()
                            if (_binding != null && binding.tvWishlistCount.text.toString() != countStr) {
                                binding.tvWishlistCount.text = countStr
                            }
                        }
                    }
                    launch {
                        BookAppRepository.observeOrders(requireContext(), uid).collect { orders ->
                            val countStr = orders.size.toString()
                            if (_binding != null && binding.tvOrdersCount.text.toString() != countStr) {
                                binding.tvOrdersCount.text = countStr
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val localUser = sessionManager.getCurrentUser()
        bindUser(localUser)

        val uid = localUser.id
        if (uid.isNotBlank()) {
            viewLifecycleOwner.lifecycleScope.launch {
                BookAppRepository.getUserProfile(requireContext(), uid)?.let { roomUser ->
                    if (roomUser != localUser) {
                        sessionManager.saveUserSession(roomUser, enableBiometric = roomUser.isBiometricEnabled)
                        if (_binding != null) {
                            bindUser(roomUser)
                        }
                    }
                }
            }
        }
    }

    private fun showLanguagePicker() {
        val languages = arrayOf(getString(R.string.lbl_english), getString(R.string.lbl_french))
        val codes = arrayOf("en", "fr")
        val currentIdx = if (LocaleHelper.getLanguage(requireContext()) == "fr") 1 else 0

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.lbl_select_language))
            .setSingleChoiceItems(languages, currentIdx) { dialog, which ->
                dialog.dismiss()
                LocaleHelper.setLocale(requireContext(), codes[which])
                (activity as? BaseActivity)?.recreateSmoothly {
                    putExtra(MainActivity.EXTRA_SELECTED_TAB, R.id.nav_profile)
                }
            }
            .show()
    }

    private fun bindUser(user: User) {
        val targetName = user.fullName.ifBlank { "BookApp User" }
        if (binding.tvUserName.text.toString() != targetName) {
            binding.tvUserName.text = targetName
        }
        if (binding.tvUserEmail.text.toString() != user.email) {
            binding.tvUserEmail.text = user.email
        }

        if (lastLoadedAvatarUrl != user.profileImageUrl) {
            lastLoadedAvatarUrl = user.profileImageUrl
            if (user.profileImageUrl.isNotBlank()) {
                Glide.with(this)
                    .load(user.profileImageUrl)
                    .placeholder(R.drawable.ic_profile)
                    .error(R.drawable.ic_profile)
                    .circleCrop()
                    .into(binding.ivAvatar)
            } else {
                binding.ivAvatar.setImageResource(R.drawable.ic_profile)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        lastLoadedAvatarUrl = null
        _binding = null
    }
}
