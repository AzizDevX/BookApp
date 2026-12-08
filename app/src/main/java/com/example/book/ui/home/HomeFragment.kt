package com.example.book.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.book.R
import com.example.book.databinding.FragmentHomeBinding
import com.example.book.util.ScrollAnimationHelper
import com.example.book.util.SessionManager

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = SessionManager(requireContext()).getCurrentUser()
        val firstName = user.fullName.substringBefore(" ").ifBlank { "Reader" }
        binding.tvGreeting.text = "${getString(R.string.lbl_good_morning)}, $firstName"
        ScrollAnimationHelper.attachScrollReveal(binding.scrollHome)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
