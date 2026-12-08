package com.example.book.ui.auth

import android.os.Bundle
import android.os.CountDownTimer
import android.util.Patterns
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityForgotPasswordBinding
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CooldownManager
import kotlinx.coroutines.launch

class ForgotPasswordActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityForgotPasswordBinding
    private lateinit var cooldownManager: CooldownManager
    private var resetTimer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbar, bottomView = binding.layoutForgotSheet)

        cooldownManager = CooldownManager(this)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }

        // Resume active countdown if user re-opens screen
        syncCooldownUi()

        binding.btnSendReset.setOnClickListener {
            val remaining = cooldownManager.getRemainingSeconds(CooldownManager.KEY_RESET_PASSWORD)
            if (remaining > 0) {
                AppFeedback.showInfo(binding.root, getString(R.string.msg_wait_cooldown, remaining))
                return@setOnClickListener
            }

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
                // Check Room DB (returns same neutral message for security against enumeration)
                BookAppRepository.emailExists(this@ForgotPasswordActivity, email)
                cooldownManager.startCooldown(CooldownManager.KEY_RESET_PASSWORD)
                syncCooldownUi()
                AppFeedback.showSuccess(binding.root, getString(R.string.msg_reset_sent_if_valid))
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
}
