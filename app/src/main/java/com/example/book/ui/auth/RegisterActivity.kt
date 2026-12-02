@file:Suppress("DEPRECATION")

package com.example.book.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.FirebaseRepository
import com.example.book.databinding.ActivityRegisterBinding
import com.example.book.model.User
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.SessionManager
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch

class RegisterActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityRegisterBinding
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
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.layoutHeader, bottomView = binding.cardRegisterContent)

        sessionManager = SessionManager(this)
        setupListeners()
    }

    private fun setupListeners() {
        binding.etFullName.doAfterTextChanged { binding.tilFullName.error = null }
        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }
        binding.etPhone.doAfterTextChanged { binding.tilPhone.error = null }
        binding.etPassword.doAfterTextChanged { binding.tilPassword.error = null }
        binding.etConfirmPassword.doAfterTextChanged { binding.tilConfirmPassword.error = null }

        binding.btnRegister.setOnClickListener { attemptRegister() }
        binding.btnGoogleLogin.setOnClickListener {
            googleSignInLauncher.launch(googleSignInClient.signInIntent)
        }
        binding.tvLoginLink.setOnClickListener { finish() }
    }

    private fun attemptRegister() {
        val fullName = binding.etFullName.text?.toString()?.trim().orEmpty()
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        val phone = binding.etPhone.text?.toString()?.trim().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()
        val confirmPassword = binding.etConfirmPassword.text?.toString().orEmpty()

        var valid = true
        if (fullName.isEmpty()) {
            binding.tilFullName.error = getString(R.string.err_field_required)
            valid = false
        }

        if (email.isEmpty()) {
            binding.tilEmail.error = getString(R.string.err_field_required)
            valid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.error = getString(R.string.err_invalid_email)
            valid = false
        }

        if (phone.isEmpty()) {
            binding.tilPhone.error = getString(R.string.err_field_required)
            valid = false
        }

        if (password.isEmpty()) {
            binding.tilPassword.error = getString(R.string.err_field_required)
            valid = false
        } else if (password.length < 6) {
            binding.tilPassword.error = getString(R.string.err_password_short)
            valid = false
        }

        if (confirmPassword != password) {
            binding.tilConfirmPassword.error = getString(R.string.err_password_mismatch)
            valid = false
        }

        if (!valid) return

        setLoading(true)
        lifecycleScope.launch {
            val result = FirebaseRepository.registerWithEmail(fullName, email, phone, password)
            setLoading(false)
            result.onSuccess { user ->
                sessionManager.saveUserSession(user, enableBiometric = true)
                navigateToHome()
            }.onFailure { err ->
                binding.tilEmail.error = err.localizedMessage ?: getString(R.string.err_invalid_email)
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.btnRegister.isEnabled = !loading
        binding.btnGoogleLogin.isEnabled = !loading
    }

    private fun navigateToHome() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}
