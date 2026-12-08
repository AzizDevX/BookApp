package com.example.book.ui.profile

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivitySettingsBinding
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CooldownManager
import com.example.book.util.LocaleHelper
import com.example.book.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class SettingsActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var cooldownManager: CooldownManager
    private var ignoreBiometricSwitchEvent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarSettings)

        sessionManager = SessionManager(this)
        cooldownManager = CooldownManager(this)

        binding.toolbarSettings.setNavigationOnClickListener { finish() }
        syncCurrentUi()
        setupListeners()
    }

    private fun syncCurrentUi() {
        val currentUser = sessionManager.getCurrentUser()
        ignoreBiometricSwitchEvent = true
        binding.switchBiometric.isChecked =
            currentUser.isBiometricEnabled && sessionManager.canUseBiometricLogin()
        ignoreBiometricSwitchEvent = false

        binding.tvCurrentLanguage.text = if (LocaleHelper.getLanguage(this) == "fr") {
            getString(R.string.lbl_french)
        } else {
            getString(R.string.lbl_english)
        }
    }

    private fun setupListeners() {
        binding.switchBiometric.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreBiometricSwitchEvent) return@setOnCheckedChangeListener
            if (isChecked) {
                startLinkBiometricFlow()
            } else {
                disableBiometric()
            }
        }

        binding.rowLanguage.setOnClickListener { showLanguagePicker() }

        binding.rowChangePassword.setOnClickListener {
            val remaining = cooldownManager.getRemainingSeconds(CooldownManager.KEY_RESET_PASSWORD)
            if (remaining > 0) {
                AppFeedback.showInfo(binding.root, getString(R.string.msg_wait_cooldown, remaining))
            } else {
                cooldownManager.startCooldown(CooldownManager.KEY_RESET_PASSWORD)
                AppFeedback.showSuccess(binding.root, getString(R.string.msg_reset_sent_if_valid))
            }
        }
    }

    private fun startLinkBiometricFlow() {
        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK

        if (biometricManager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            setBiometricSwitchSilently(false)
            AppFeedback.showInfo(binding.root, getString(R.string.msg_biometric_not_available))
            return
        }

        val currentUser = sessionManager.getCurrentUser()
        lifecycleScope.launch {
            val hasPassword = BookAppRepository.hasLocalPassword(this@SettingsActivity, currentUser.id)
            if (hasPassword) {
                promptPasswordThenBiometric(currentUser.id, currentUser.email, authenticators)
            } else {
                promptBiometricScan(currentUser.id, password = null, authenticators = authenticators)
            }
        }
    }

    private fun promptPasswordThenBiometric(
        userId: String,
        email: String,
        authenticators: Int
    ) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = getString(R.string.hint_password)
        }
        val container = FrameLayout(this).apply {
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.lbl_verify_password_title))
            .setMessage(getString(R.string.lbl_verify_password_msg, email))
            .setView(container)
            .setCancelable(false)
            .setNegativeButton(getString(R.string.lbl_cancel)) { _, _ ->
                setBiometricSwitchSilently(false)
            }
            .setPositiveButton(getString(R.string.lbl_link)) { _, _ ->
                val enteredPassword = input.text?.toString().orEmpty()
                lifecycleScope.launch {
                    val verifyResult = BookAppRepository.verifyPasswordAndSetBiometric(
                        context = this@SettingsActivity,
                        userId = userId,
                        password = enteredPassword,
                        enable = false // wait for biometric scan before enabling
                    )
                    verifyResult.onSuccess {
                        promptBiometricScan(userId, enteredPassword, authenticators)
                    }.onFailure {
                        setBiometricSwitchSilently(false)
                        AppFeedback.showError(binding.root, getString(R.string.err_wrong_password))
                    }
                }
            }
            .show()
    }

    private fun promptBiometricScan(
        userId: String,
        password: String?,
        authenticators: Int
    ) {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    lifecycleScope.launch {
                        BookAppRepository.verifyPasswordAndSetBiometric(
                            context = this@SettingsActivity,
                            userId = userId,
                            password = password,
                            enable = true
                        ).onSuccess { updatedUser ->
                            sessionManager.saveUserSession(updatedUser, enableBiometric = true)
                            sessionManager.linkBiometricAccount(updatedUser)
                            setBiometricSwitchSilently(true)
                            AppFeedback.showSuccess(binding.root, getString(R.string.msg_biometric_linked))
                        }.onFailure {
                            setBiometricSwitchSilently(false)
                        }
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    setBiometricSwitchSilently(false)
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.lbl_biometric_title))
            .setSubtitle(getString(R.string.lbl_biometric_subtitle))
            .setNegativeButtonText(getString(R.string.lbl_cancel))
            .setAllowedAuthenticators(authenticators)
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    private fun disableBiometric() {
        val currentUser = sessionManager.getCurrentUser()
        lifecycleScope.launch {
            BookAppRepository.verifyPasswordAndSetBiometric(
                context = this@SettingsActivity,
                userId = currentUser.id,
                password = null,
                enable = false
            )
            sessionManager.unlinkBiometric()
            sessionManager.saveUserSession(currentUser.copy(isBiometricEnabled = false), enableBiometric = false)
            AppFeedback.showInfo(binding.root, getString(R.string.msg_biometric_unlinked))
        }
    }

    private fun setBiometricSwitchSilently(checked: Boolean) {
        ignoreBiometricSwitchEvent = true
        binding.switchBiometric.isChecked = checked
        ignoreBiometricSwitchEvent = false
    }

    private fun showLanguagePicker() {
        val languages = arrayOf(getString(R.string.lbl_english), getString(R.string.lbl_french))
        val codes = arrayOf("en", "fr")
        val currentIdx = if (LocaleHelper.getLanguage(this) == "fr") 1 else 0

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.lbl_select_language))
            .setSingleChoiceItems(languages, currentIdx) { dialog, which ->
                LocaleHelper.setLocale(this, codes[which])
                dialog.dismiss()
                val intent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                finish()
            }
            .show()
    }
}
