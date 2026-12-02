@file:Suppress("DEPRECATION")

package com.example.book.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.FirebaseRepository
import com.example.book.databinding.ActivityLoginBinding
import com.example.book.model.User
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.SessionManager
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch

class LoginActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityLoginBinding
    private lateinit var sessionManager: SessionManager

    private val googleSignInClient: GoogleSignInClient by lazy {
        val builder = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
        val webClientIdRes = resources.getIdentifier("default_web_client_id", "string", packageName)
        if (webClientIdRes != 0) {
            builder.requestIdToken(getString(webClientIdRes))
        }
        GoogleSignIn.getClient(this, builder.build())
    }

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken != null) {
                setLoading(true)
                lifecycleScope.launch {
                    val authResult = FirebaseRepository.loginWithGoogleIdToken(idToken)
                    setLoading(false)
                    authResult.onSuccess { user ->
                        sessionManager.saveUserSession(user, enableBiometric = true)
                        navigateToHome()
                    }.onFailure { err ->
                        AppFeedback.showError(binding.root, err.localizedMessage ?: "Google Sign-In failed")
                    }
                }
            } else {
                val user = User(
                    id = account.id ?: "google_${System.currentTimeMillis()}",
                    fullName = account.displayName ?: "Google User",
                    email = account.email ?: "",
                    profileImageUrl = account.photoUrl?.toString() ?: "",
                    isGoogleLinked = true,
                    isBiometricEnabled = true
                )
                sessionManager.saveUserSession(user, enableBiometric = true)
                navigateToHome()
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

        setLoading(true)
        lifecycleScope.launch {
            val result = FirebaseRepository.loginWithEmail(email, password)
            setLoading(false)
            result.onSuccess { user ->
                sessionManager.saveUserSession(user, enableBiometric = true)
                navigateToHome()
            }.onFailure { err ->
                binding.tilPassword.error = err.localizedMessage ?: getString(R.string.err_invalid_credentials)
            }
        }
    }

    private fun launchBiometricLogin() {
        if (!sessionManager.canUseBiometricLogin()) {
            AppFeedback.showInfo(binding.root, getString(R.string.msg_biometric_enable_first))
            return
        }

        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK

        if (biometricManager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            AppFeedback.showInfo(binding.root, getString(R.string.msg_biometric_not_available))
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    sessionManager.restoreBiometricSession()
                    navigateToHome()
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

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.lbl_biometric_title))
            .setSubtitle(getString(R.string.lbl_biometric_subtitle))
            .setNegativeButtonText(getString(R.string.lbl_cancel))
            .setAllowedAuthenticators(authenticators)
            .build()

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
}
