package com.example.book.ui.auth

import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import com.example.book.R
import com.example.book.databinding.ActivityForgotPasswordBinding
import com.example.book.ui.base.BaseActivity

class ForgotPasswordActivity : BaseActivity() {

    private lateinit var binding: ActivityForgotPasswordBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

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

            Toast.makeText(this, getString(R.string.msg_reset_sent), Toast.LENGTH_LONG).show()
            finish()
        }
    }
}
