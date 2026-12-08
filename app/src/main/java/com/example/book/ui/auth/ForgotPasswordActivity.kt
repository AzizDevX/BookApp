package com.example.book.ui.auth

import android.os.Bundle
import android.os.CountDownTimer
import android.util.Patterns
import android.view.View
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityForgotPasswordBinding
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CooldownManager
import com.example.book.util.EmailService
import kotlinx.coroutines.launch

class ForgotPasswordActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityForgotPasswordBinding
    private lateinit var cooldownManager: CooldownManager
    private var resetTimer: CountDownTimer? = null
    private var generatedResetCode: String = ""
    private var pendingEmail: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbar, bottomView = binding.layoutForgotSheet)

        cooldownManager = CooldownManager(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }
        binding.etResetCode.doAfterTextChanged { binding.tilResetCode.error = null }
        binding.etNewPassword.doAfterTextChanged { binding.tilNewPassword.error = null }
        binding.etConfirmNewPassword.doAfterTextChanged { binding.tilConfirmNewPassword.error = null }

        handleDeepLinkIfPresent()
        handleIntentExtrasIfPresent()
        syncCooldownUi()

        binding.btnSendReset.setOnClickListener { sendResetCode() }
        binding.btnConfirmReset.setOnClickListener { confirmPasswordReset() }
    }

    private fun handleDeepLinkIfPresent() {
        val data = intent?.data ?: return
        val emailParam = data.getQueryParameter("email").orEmpty()
        val codeParam = data.getQueryParameter("code").orEmpty()
        if (emailParam.isNotBlank()) {
            pendingEmail = emailParam
            binding.etEmail.setText(emailParam)
            if (codeParam.isNotBlank()) {
                generatedResetCode = codeParam
                binding.etResetCode.setText(codeParam)
            }
            binding.layoutResetStep.visibility = View.VISIBLE
        }
    }

    private fun handleIntentExtrasIfPresent() {
        val extraEmail = intent?.getStringExtra(EXTRA_EMAIL).orEmpty()
        val extraCode = intent?.getStringExtra(EXTRA_EXPECTED_CODE).orEmpty()
        if (extraEmail.isNotBlank() && extraCode.isNotBlank()) {
            pendingEmail = extraEmail
            generatedResetCode = extraCode
            binding.etEmail.setText(extraEmail)
            binding.layoutResetStep.visibility = View.VISIBLE
        }
    }

    private fun sendResetCode() {
        val remaining = cooldownManager.getRemainingSeconds(CooldownManager.KEY_RESET_PASSWORD)
        if (remaining > 0) {
            AppFeedback.showInfo(binding.root, getString(R.string.msg_wait_cooldown, remaining))
            return
        }

        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        if (email.isEmpty()) {
            binding.tilEmail.error = getString(R.string.err_field_required)
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.error = getString(R.string.err_invalid_email)
            return
        }

        binding.btnSendReset.isEnabled = false
        lifecycleScope.launch {
            val exists = BookAppRepository.emailExists(this@ForgotPasswordActivity, email)
            cooldownManager.startCooldown(CooldownManager.KEY_RESET_PASSWORD)
            syncCooldownUi()

            if (!exists) {
                AppFeedback.showSuccess(binding.root, getString(R.string.msg_reset_sent_if_valid))
                return@launch
            }

            pendingEmail = email
            generatedResetCode = (100000..999999).random().toString()
            binding.layoutResetStep.visibility = View.VISIBLE

            val sendResult = EmailService.sendPasswordReset(
                context = this@ForgotPasswordActivity,
                toEmail = email,
                code = generatedResetCode
            )
            if (sendResult.sentOverEmail) {
                AppFeedback.showSuccess(binding.root, getString(R.string.msg_reset_sent))
            } else if (!sendResult.errorMessage.isNullOrBlank()) {
                AppFeedback.showError(binding.root, "Email error: ${sendResult.errorMessage}")
            } else {
                AppFeedback.showInfo(
                    binding.root,
                    getString(R.string.msg_reset_code_demo, email, generatedResetCode)
                )
            }
        }
    }

    private fun confirmPasswordReset() {
        val enteredCode = binding.etResetCode.text?.toString()?.trim().orEmpty()
        val newPassword = binding.etNewPassword.text?.toString().orEmpty()
        val confirmPassword = binding.etConfirmNewPassword.text?.toString().orEmpty()

        var valid = true
        if (generatedResetCode.isEmpty() || enteredCode != generatedResetCode) {
            binding.tilResetCode.error = getString(R.string.err_invalid_code)
            valid = false
        }
        if (newPassword.length < 6) {
            binding.tilNewPassword.error = getString(R.string.err_password_short)
            valid = false
        }
        if (confirmPassword != newPassword) {
            binding.tilConfirmNewPassword.error = getString(R.string.err_password_mismatch)
            valid = false
        }
        if (!valid) return

        binding.btnConfirmReset.isEnabled = false
        lifecycleScope.launch {
            val result = BookAppRepository.resetPassword(
                context = this@ForgotPasswordActivity,
                email = pendingEmail,
                newPassword = newPassword
            )
            binding.btnConfirmReset.isEnabled = true
            result.onSuccess {
                AppFeedback.showSuccess(binding.root, getString(R.string.msg_password_reset_success))
                binding.root.postDelayed({ finish() }, 900)
            }.onFailure { err ->
                AppFeedback.showError(binding.root, err.localizedMessage ?: "Reset failed")
            }
        }
    }

    private fun syncCooldownUi() {
        resetTimer?.cancel()
        resetTimer = cooldownManager.startTimer(
            key = CooldownManager.KEY_RESET_PASSWORD,
            onTick = { secondsLeft ->
                binding.btnSendReset.isEnabled = false
                binding.btnSendReset.text = getString(R.string.btn_resend_in, secondsLeft)
            },
            onFinish = {
                binding.btnSendReset.isEnabled = true
                binding.btnSendReset.text = getString(R.string.btn_send_reset)
            }
        )
    }

    override fun onDestroy() {
        resetTimer?.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_EMAIL = "extra_email"
        const val EXTRA_EXPECTED_CODE = "extra_expected_code"
    }
}
