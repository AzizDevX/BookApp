package com.example.book.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.databinding.ActivityRegisterBinding
import com.example.book.model.User
import com.example.book.ui.base.BaseActivity
import com.example.book.util.SessionManager
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException

class RegisterActivity : BaseActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var googleSignInClient: GoogleSignInClient

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val user = User(
                id = account.id ?: "google_${System.currentTimeMillis()}",
                fullName = account.displayName ?: "Google User",
                email = account.email ?: "",
                profileImageUrl = account.photoUrl?.toString() ?: "",
                isGoogleLinked = true,
                isBiometricEnabled = true
            )
            sessionManager.saveUserSession(user, enableBiometric = true)
            Toast.makeText(this, getString(R.string.msg_register_success), Toast.LENGTH_SHORT).show()
            navigateToHome()
        } catch (e: ApiException) {
            Toast.makeText(this, getString(R.string.msg_google_not_configured), Toast.LENGTH_LONG).show()
            val demoGoogleUser = User(
                id = "google_demo",
                fullName = "Aziz Google",
                email = "aziz.gmail@gmail.com",
                isGoogleLinked = true,
                isBiometricEnabled = true
            )
            sessionManager.saveUserSession(demoGoogleUser, enableBiometric = true)
            navigateToHome()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)
        setupGoogleSignIn()
        setupListeners()
    }

    private fun setupGoogleSignIn() {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)
    }

    private fun setupListeners() {
        binding.etFullName.doAfterTextChanged { binding.tilFullName.error = null }
        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }
        binding.etPhone.doAfterTextChanged { binding.tilPhone.error = null }
        binding.etPassword.doAfterTextChanged { binding.tilPassword.error = null }
        binding.etConfirmPassword.doAfterTextChanged { binding.tilConfirmPassword.error = null }

        binding.btnRegister.setOnClickListener { attemptRegister() }

        binding.btnGoogleLogin.setOnClickListener {
            googleSignInClient.signOut().addOnCompleteListener {
                googleSignInLauncher.launch(googleSignInClient.signInIntent)
            }
        }

        binding.tvLoginLink.setOnClickListener {
            finish()
        }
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

        sessionManager.registerLocalAccount(fullName, email, phone, password)
        Toast.makeText(this, getString(R.string.msg_register_success), Toast.LENGTH_SHORT).show()
        navigateToHome()
    }

    private fun navigateToHome() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}
