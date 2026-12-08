package com.example.book.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.FragmentProfileBinding
import com.example.book.model.User
import com.example.book.ui.auth.LoginActivity
import com.example.book.util.LocaleHelper
import com.example.book.util.SessionManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!
    private lateinit var sessionManager: SessionManager
    private var favoritesJob: Job? = null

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

        val openSettings = View.OnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }
        binding.rowSettings.setOnClickListener(openSettings)
        binding.btnTopSettings.setOnClickListener(openSettings)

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
    }

    override fun onResume() {
        super.onResume()
        val localUser = sessionManager.getCurrentUser()
        bindUser(localUser)

        val uid = localUser.id
        if (uid.isNotBlank()) {
            viewLifecycleOwner.lifecycleScope.launch {
                BookAppRepository.getUserProfile(requireContext(), uid)?.let { roomUser ->
                    sessionManager.saveUserSession(roomUser, enableBiometric = roomUser.isBiometricEnabled)
                    if (_binding != null) {
                        bindUser(roomUser)
                    }
                }
            }
            favoritesJob?.cancel()
            favoritesJob = viewLifecycleOwner.lifecycleScope.launch {
                BookAppRepository.observeFavorites(requireContext(), uid).collect { favorites ->
                    if (_binding != null) {
                        binding.tvWishlistCount.text = favorites.size.toString()
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        favoritesJob?.cancel()
        favoritesJob = null
    }

    private fun bindUser(user: User) {
        binding.tvUserName.text = user.fullName.ifBlank { "BookApp User" }
        binding.tvUserEmail.text = user.email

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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
