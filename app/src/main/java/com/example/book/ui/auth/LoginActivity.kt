@file:Suppress("DEPRECATION")

package com.example.book.ui.auth

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.Patterns
import android.widget.EditText
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityLoginBinding
import com.example.book.model.User
import com.example.book.ui.admin.AdminDashboardActivity
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AdminCredentials
import com.example.book.util.AppFeedback
import com.example.book.util.BiometricHelper
import com.example.book.util.SessionManager
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class LoginActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityLoginBinding
    private lateinit var sessionManager: SessionManager

    private val googleSignInClient: GoogleSignInClient by lazy {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .build()
        GoogleSignIn.getClient(this, gso)
    }

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            setLoading(true)
            lifecycleScope.launch {
                val authResult = BookAppRepository.loginWithGoogle(
                    context = this@LoginActivity,
                    googleId = account.id.orEmpty(),
                    fullName = account.displayName.orEmpty(),
                    email = account.email.orEmpty(),
                    photoUrl = account.photoUrl?.toString().orEmpty()
                )
                setLoading(false)
                authResult.onSuccess { user ->
                    sessionManager.saveUserSession(user, enableBiometric = user.isBiometricEnabled)
                    navigateToHome()
                }.onFailure { err ->
                    AppFeedback.showError(binding.root, err.localizedMessage ?: "Google Sign-In failed")
                }
            }
        } catch (e: ApiException) {
            AppFeedback.showError(binding.root, "Google Sign-In failed (${e.statusCode})")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.layoutHeader, bottomView = binding.cardLoginContent)

        sessionManager = SessionManager(this)
        setupListeners()
    }

    private fun setupListeners() {
        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }
        binding.etPassword.doAfterTextChanged { binding.tilPassword.error = null }

        binding.btnLogin.setOnClickListener { attemptEmailLogin() }
        binding.btnGoogleLogin.setOnClickListener {
            googleSignInLauncher.launch(googleSignInClient.signInIntent)
        }
        binding.btnFaceId.setOnClickListener { launchBiometricLogin() }

        binding.tvForgotPassword.setOnClickListener {
            startActivity(Intent(this, ForgotPasswordActivity::class.java))
        }

        binding.tvRegisterLink.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun attemptEmailLogin() {
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()

        var valid = true
        if (email.isEmpty()) {
            binding.tilEmail.error = getString(R.string.err_field_required)
            valid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.error = getString(R.string.err_invalid_email)
            valid = false
        }

        if (password.isEmpty()) {
            binding.tilPassword.error = getString(R.string.err_field_required)
            valid = false
        } else if (password.length < 6) {
            binding.tilPassword.error = getString(R.string.err_password_short)
            valid = false
        }

        if (!valid) return

        if (AdminCredentials.isAdminEmail(email)) {
            if (AdminCredentials.matches(email, password)) {
                sessionManager.saveAdminSession()
                navigateToAdmin()
            } else {
                binding.tilPassword.error = getString(R.string.err_invalid_credentials)
                AppFeedback.showError(binding.root, getString(R.string.err_invalid_credentials))
            }
            return
        }

        setLoading(true)
        lifecycleScope.launch {
            val result = BookAppRepository.loginWithEmail(this@LoginActivity, email, password)
            setLoading(false)
            result.onSuccess { user ->
                sessionManager.saveUserSession(user, enableBiometric = user.isBiometricEnabled)
                navigateToHome()
            }.onFailure {
                val errMsg = getString(R.string.err_invalid_credentials)
                binding.tilPassword.error = errMsg
                AppFeedback.showError(binding.root, errMsg)
            }
        }
    }

    private fun launchBiometricLogin() {
        val authMode = BiometricHelper.getAuthMode(this)
        if (authMode == BiometricHelper.AuthMode.UNAVAILABLE) {
            AppFeedback.showInfo(binding.root, getString(R.string.msg_biometric_not_available))
            return
        }

        lifecycleScope.launch {
            val typedEmail = binding.etEmail.text?.toString()?.trim()?.lowercase().orEmpty()

            if (sessionManager.isAdminBiometricEnabled()) {
                if (typedEmail.isNotBlank() && typedEmail != AdminCredentials.EMAIL.lowercase()) {
                    AppFeedback.showInfo(
                        binding.root,
                        getString(R.string.msg_biometric_one_account_only, AdminCredentials.EMAIL)
                    )
                    return@launch
                }
                authenticateAdmin(authMode)
                return@launch
            }

            val linkedUsers = BookAppRepository.getBiometricUsers(this@LoginActivity)

            if (linkedUsers.isNotEmpty()) {
                val linkedOwner = linkedUsers.first()
                if (typedEmail.isNotBlank() && linkedUsers.none { it.email.lowercase() == typedEmail }) {
                    AppFeedback.showInfo(
                        binding.root,
                        getString(R.string.msg_biometric_one_account_only, linkedOwner.email)
                    )
                    return@launch
                }
                val matched = linkedUsers.firstOrNull { it.email.lowercase() == typedEmail } ?: linkedOwner
                authenticateForUser(matched, passwordToLink = null, shouldEnable = false, authMode = authMode)
                return@launch
            }

            // No account has biometric enabled yet — allow linking an existing account on this device
            val allUsers = BookAppRepository.getAllUsers(this@LoginActivity)
            if (allUsers.isEmpty()) {
                AppFeedback.showInfo(binding.root, getString(R.string.msg_no_account_on_device))
                return@launch
            }

            pickAccount(allUsers, typedEmail) { targetUser ->
                startLinkAndLogin(targetUser, authMode)
            }
        }
    }

    private fun authenticateAdmin(authMode: BiometricHelper.AuthMode) {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    sessionManager.saveAdminSession()
                    navigateToAdmin()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        AppFeedback.showError(binding.root, errString.toString())
                    }
                }
            }
        )

        val promptInfo = BiometricHelper.buildPromptInfo(
            title = getString(R.string.lbl_biometric_title),
            subtitle = "${AdminCredentials.EMAIL} • ${getString(R.string.lbl_biometric_subtitle)}",
            cancelText = getString(R.string.lbl_cancel),
            mode = authMode
        )

        biometricPrompt.authenticate(promptInfo)
    }

    private fun pickAccount(
        users: List<User>,
        typedEmail: String,
        onPicked: (User) -> Unit
    ) {
        val matchedByEmail = users.firstOrNull { it.email.lowercase() == typedEmail }
        when {
            matchedByEmail != null -> onPicked(matchedByEmail)
            users.size == 1 -> onPicked(users.first())
            else -> {
                val labels = users.map { "${it.fullName} (${it.email})" }.toTypedArray()
                MaterialAlertDialogBuilder(this@LoginActivity)
                    .setTitle(getString(R.string.lbl_choose_biometric_account))
                    .setItems(labels) { _, index -> onPicked(users[index]) }
                    .show()
            }
        }
    }

    private fun startLinkAndLogin(user: User, authMode: BiometricHelper.AuthMode) {
        lifecycleScope.launch {
            val hasPassword = BookAppRepository.hasLocalPassword(this@LoginActivity, user.id)
            if (!hasPassword) {
                authenticateForUser(user, passwordToLink = null, shouldEnable = true, authMode = authMode)
                return@launch
            }

            val input = EditText(this@LoginActivity).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                hint = getString(R.string.hint_password)
            }
            val container = FrameLayout(this@LoginActivity).apply {
                val pad = (20 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad / 2, pad, 0)
                addView(input)
            }

            MaterialAlertDialogBuilder(this@LoginActivity)
                .setTitle(getString(R.string.lbl_verify_password_title))
                .setMessage(getString(R.string.lbl_verify_password_msg, user.email))
                .setView(container)
                .setNegativeButton(getString(R.string.lbl_cancel), null)
                .setPositiveButton(getString(R.string.lbl_link)) { _, _ ->
                    val enteredPassword = input.text?.toString().orEmpty()
                    lifecycleScope.launch {
                        BookAppRepository.verifyPasswordAndSetBiometric(
                            context = this@LoginActivity,
                            userId = user.id,
                            password = enteredPassword,
                            enable = false
                        ).onSuccess {
                            authenticateForUser(
                                user = user,
                                passwordToLink = enteredPassword,
                                shouldEnable = true,
                                authMode = authMode
                            )
                        }.onFailure {
                            AppFeedback.showError(binding.root, getString(R.string.err_wrong_password))
                        }
                    }
                }
                .show()
        }
    }

    private fun authenticateForUser(
        user: User,
        passwordToLink: String?,
        shouldEnable: Boolean,
        authMode: BiometricHelper.AuthMode
    ) {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    if (shouldEnable) {
                        lifecycleScope.launch {
                            BookAppRepository.verifyPasswordAndSetBiometric(
                                context = this@LoginActivity,
                                userId = user.id,
                                password = passwordToLink,
                                enable = true
                            ).onSuccess { updatedUser ->
                                sessionManager.saveUserSession(updatedUser, enableBiometric = true)
                                sessionManager.linkBiometricAccount(updatedUser)
                                navigateToHome()
                            }.onFailure {
                                AppFeedback.showError(binding.root, getString(R.string.err_wrong_password))
                            }
                        }
                    } else {
                        sessionManager.saveUserSession(user, enableBiometric = true)
                        navigateToHome()
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        AppFeedback.showError(binding.root, errString.toString())
                    }
                }
            }
        )

        val promptInfo = BiometricHelper.buildPromptInfo(
            title = getString(R.string.lbl_biometric_title),
            subtitle = "${user.email} • ${getString(R.string.lbl_biometric_subtitle)}",
            cancelText = getString(R.string.lbl_cancel),
            mode = authMode
        )

        biometricPrompt.authenticate(promptInfo)
    }

    private fun setLoading(loading: Boolean) {
        binding.btnLogin.isEnabled = !loading
        binding.btnGoogleLogin.isEnabled = !loading
        binding.btnFaceId.isEnabled = !loading
    }

    private fun navigateToHome() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

    private fun navigateToAdmin() {
        val intent = Intent(this, AdminDashboardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

}
