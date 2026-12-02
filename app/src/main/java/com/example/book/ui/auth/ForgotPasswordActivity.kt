package com.example.book.ui.auth

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Patterns
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.book.R
import com.example.book.data.FirebaseRepository
import com.example.book.databinding.ActivityForgotPasswordBinding
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import kotlinx.coroutines.launch

class ForgotPasswordActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityForgotPasswordBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbar, bottomView = binding.layoutForgotPassword)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }

        binding.btnSendReset.setOnClickListener {
            val email = binding.etEmail.text?.toString()?.trim().orEmpty()
            if (email.isEmpty()) {
                binding.tilEmail.error = getString(R.string.err_field_required)
                return@setOnClickListener
            }
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.tilEmail.error = getString(R.string.err_invalid_email)
                return@setOnClickListener
            }

            binding.btnSendReset.isEnabled = false
            lifecycleScope.launch {
                val result = FirebaseRepository.sendPasswordReset(email)
                binding.btnSendReset.isEnabled = true
                result.onSuccess {
                    AppFeedback.showSuccess(binding.root, getString(R.string.msg_reset_sent))
                    Handler(Looper.getMainLooper()).postDelayed({ finish() }, 1200)
                }.onFailure { err ->
                    binding.tilEmail.error = err.localizedMessage
                }
            }
        }
    }
}
