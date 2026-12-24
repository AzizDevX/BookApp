package com.example.book.ui.profile

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivitySettingsBinding
import com.example.book.ui.auth.LoginActivity
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AdminCredentials
import com.example.book.util.AppFeedback
import com.example.book.util.BiometricHelper
import com.example.book.util.LocaleHelper
import com.example.book.util.ScrollAnimationHelper
import com.example.book.util.SessionManager
import com.example.book.util.ThemeHelper
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class SettingsActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var sessionManager: SessionManager
    private var ignoreBiometricSwitchEvent = false
    private var ignoreDarkModeSwitchEvent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarSettings)

        sessionManager = SessionManager(this)

        binding.toolbarSettings.setNavigationOnClickListener { finish() }
        ScrollAnimationHelper.attachScrollReveal(binding.scrollSettings)
        syncCurrentUi()
        setupListeners()
    }

    private fun syncCurrentUi() {
        val isAdmin = sessionManager.isAdminSession()
        val currentUser = sessionManager.getCurrentUser()
        binding.btnDeleteAccount.visibility = if (isAdmin) View.GONE else View.VISIBLE

        ignoreBiometricSwitchEvent = true
        binding.switchBiometric.isChecked =
            if (isAdmin) sessionManager.isAdminBiometricEnabled() else currentUser.isBiometricEnabled
        ignoreBiometricSwitchEvent = false

        ignoreDarkModeSwitchEvent = true
        binding.switchDarkMode.isChecked = ThemeHelper.isDarkModeEnabled(this)
        ignoreDarkModeSwitchEvent = false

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

        binding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreDarkModeSwitchEvent) return@setOnCheckedChangeListener
            ThemeHelper.setDarkMode(this, isChecked)
        }

        binding.rowLanguage.setOnClickListener { showLanguagePicker() }
        binding.btnDeleteAccount.setOnClickListener { showDeleteAccountConfirmation() }
    }

    private fun startLinkBiometricFlow() {
        val authMode = BiometricHelper.getAuthMode(this)
        if (authMode == BiometricHelper.AuthMode.UNAVAILABLE) {
            setBiometricSwitchSilently(false)
            AppFeedback.showInfo(binding.root, getString(R.string.msg_biometric_not_available))
            return
        }

        val isAdmin = sessionManager.isAdminSession()
        val currentUser = sessionManager.getCurrentUser()
        lifecycleScope.launch {
            val conflictEmail = BookAppRepository.getBiometricConflictEmail(
                context = this@SettingsActivity,
                currentUserId = currentUser.id,
                isAdmin = isAdmin
            )
            if (conflictEmail != null) {
                setBiometricSwitchSilently(false)
                MaterialAlertDialogBuilder(this@SettingsActivity)
                    .setTitle(getString(R.string.lbl_biometric_title))
                    .setMessage(getString(R.string.msg_biometric_one_account_only, conflictEmail))
                    .setPositiveButton(getString(R.string.lbl_ok), null)
                    .show()
                return@launch
            }

            if (isAdmin) {
                promptPasswordThenBiometric(
                    userId = "",
                    email = AdminCredentials.EMAIL,
                    authMode = authMode,
                    isAdmin = true
                )
            } else {
                val hasPassword = BookAppRepository.hasLocalPassword(this@SettingsActivity, currentUser.id)
                if (hasPassword) {
                    promptPasswordThenBiometric(currentUser.id, currentUser.email, authMode, isAdmin = false)
                } else {
                    promptBiometricScan(currentUser.id, password = null, authMode = authMode, isAdmin = false)
                }
            }
        }
    }

    private fun promptPasswordThenBiometric(
        userId: String,
        email: String,
        authMode: BiometricHelper.AuthMode,
        isAdmin: Boolean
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
                if (isAdmin) {
                    if (AdminCredentials.matches(AdminCredentials.EMAIL, enteredPassword)) {
                        promptBiometricScan(userId = "", password = null, authMode = authMode, isAdmin = true)
                    } else {
                        setBiometricSwitchSilently(false)
                        AppFeedback.showError(binding.root, getString(R.string.err_wrong_password))
                    }
                    return@setPositiveButton
                }
                lifecycleScope.launch {
                    val verifyResult = BookAppRepository.verifyPasswordAndSetBiometric(
                        context = this@SettingsActivity,
                        userId = userId,
                        password = enteredPassword,
                        enable = false // wait for biometric scan before enabling
                    )
                    verifyResult.onSuccess {
                        promptBiometricScan(userId, enteredPassword, authMode, isAdmin = false)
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
        authMode: BiometricHelper.AuthMode,
        isAdmin: Boolean
    ) {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    if (isAdmin) {
                        sessionManager.setAdminBiometricEnabled(true)
                        setBiometricSwitchSilently(true)
                        AppFeedback.showSuccess(binding.root, getString(R.string.msg_biometric_linked))
                        return
                    }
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

        val promptInfo = BiometricHelper.buildPromptInfo(
            title = getString(R.string.lbl_biometric_title),
            subtitle = getString(R.string.lbl_biometric_subtitle),
            cancelText = getString(R.string.lbl_cancel),
            mode = authMode
        )

        biometricPrompt.authenticate(promptInfo)
    }

    private fun disableBiometric() {
        if (sessionManager.isAdminSession()) {
            sessionManager.setAdminBiometricEnabled(false)
            AppFeedback.showInfo(binding.root, getString(R.string.msg_biometric_unlinked))
            return
        }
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
                dialog.dismiss()
                LocaleHelper.setLocale(this, codes[which])
                recreateSmoothly()
            }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun showDeleteAccountConfirmation() {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.title_delete_account))
            .setMessage(getString(R.string.msg_delete_account_confirm))
            .setNegativeButton(getString(R.string.lbl_cancel), null)
            .setPositiveButton(getString(R.string.btn_delete_confirm)) { _, _ ->
                val uid = sessionManager.getCurrentUser().id
                if (uid.isBlank()) {
                    sessionManager.clearSessionOnAccountDeleted()
                    navigateToLogin()
                    return@setPositiveButton
                }
                binding.btnDeleteAccount.isEnabled = false
                val appContext = applicationContext
                lifecycleScope.launch {
                    val result = BookAppRepository.deleteUserAccount(appContext, uid)
                    if (result.isSuccess) {
                        sessionManager.clearSessionOnAccountDeleted()
                        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                            .requestEmail()
                            .build()
                        GoogleSignIn.getClient(appContext, gso).signOut()
                        Toast.makeText(appContext, R.string.msg_account_deleted, Toast.LENGTH_SHORT).show()
                        navigateToLogin()
                    } else {
                        binding.btnDeleteAccount.isEnabled = true
                        AppFeedback.showError(binding.root, getString(R.string.err_delete_account))
                    }
                }
            }
            .show()
    }

    private fun navigateToLogin() {
        val intent = Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}
