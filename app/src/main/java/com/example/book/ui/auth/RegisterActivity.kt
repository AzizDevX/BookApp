@file:Suppress("DEPRECATION")

package com.example.book.ui.auth

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.text.InputFilter
import android.util.Patterns
import android.view.View
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityRegisterBinding
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CooldownManager
import com.example.book.util.CountryPhoneSpec
import com.example.book.util.EmailService
import com.example.book.util.PhoneCountryHelper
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
    private lateinit var cooldownManager: CooldownManager
    private var resendTimer: CountDownTimer? = null

    // Pending registration data — only written to Room DB once 6-digit code is verified
    private var pendingFullName: String = ""
    private var pendingEmail: String = ""
    private var pendingPhone: String = ""
    private var pendingPassword: String = ""
    private var generatedCode: String = ""
    private var selectedCountry: CountryPhoneSpec = PhoneCountryHelper.DEFAULT_TUNISIA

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
                    context = this@RegisterActivity,
                    googleId = account.id.orEmpty(),
                    fullName = account.displayName.orEmpty(),
                    email = account.email.orEmpty(),
                    photoUrl = account.photoUrl?.toString().orEmpty()
                )
                setLoading(false)
                authResult.onSuccess { user ->
                    sessionManager.saveUserSession(user, enableBiometric = true)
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
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.layoutHeader, bottomView = binding.cardRegisterContent)

        sessionManager = SessionManager(this)
        cooldownManager = CooldownManager(this)
        setupCountryPhonePicker()
        setupListeners()
    }

    private fun setupCountryPhonePicker() {
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            PhoneCountryHelper.COUNTRIES
        )
        binding.actvCountryCode.setAdapter(adapter)
        binding.actvCountryCode.setText(selectedCountry.shortDisplay(), false)
        applyCountryPhoneRules(selectedCountry)

        binding.actvCountryCode.setOnItemClickListener { _, _, position, _ ->
            selectedCountry = PhoneCountryHelper.COUNTRIES[position]
            binding.tilPhone.error = null
            applyCountryPhoneRules(selectedCountry)
        }
    }

    private fun applyCountryPhoneRules(country: CountryPhoneSpec) {
        binding.tilPhone.helperText = null
        binding.etPhone.filters = arrayOf(InputFilter.LengthFilter(country.maxDigits + 3))
    }

    private fun setupListeners() {
        binding.etFullName.doAfterTextChanged { binding.tilFullName.error = null }
        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }
        binding.etPhone.doAfterTextChanged { binding.tilPhone.error = null }
        binding.etPassword.doAfterTextChanged { binding.tilPassword.error = null }
        binding.etConfirmPassword.doAfterTextChanged { binding.tilConfirmPassword.error = null }
        binding.etVerificationCode.doAfterTextChanged { binding.tilVerificationCode.error = null }

        binding.btnRegister.setOnClickListener { startEmailVerificationStep() }
        binding.btnGoogleLogin.setOnClickListener {
            googleSignInLauncher.launch(googleSignInClient.signInIntent)
        }
        binding.tvLoginLink.setOnClickListener { finish() }

        binding.btnVerifyCode.setOnClickListener { verifyCodeAndCreateAccount() }
        binding.btnResendCode.setOnClickListener { resendVerificationCode() }
        binding.btnBackToForm.setOnClickListener { showFormStep() }
    }

    private fun startEmailVerificationStep() {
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

        val formattedPhone = PhoneCountryHelper.validateAndFormat(selectedCountry, phone)
        if (phone.isEmpty()) {
            binding.tilPhone.error = getString(R.string.err_field_required)
            valid = false
        } else if (formattedPhone == null) {
            binding.tilPhone.error = getString(
                R.string.err_invalid_phone,
                selectedCountry.name,
                selectedCountry.example
            )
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
            val exists = BookAppRepository.emailExists(this@RegisterActivity, email)
            setLoading(false)
            if (exists) {
                binding.tilEmail.error = getString(R.string.err_email_already_registered)
                return@launch
            }

            pendingFullName = fullName
            pendingEmail = email
            pendingPhone = formattedPhone ?: phone
            pendingPassword = password

            sendCodeAndShowVerifyStep()
        }
    }

    private fun sendCodeAndShowVerifyStep() {
        generatedCode = (100000..999999).random().toString()
        binding.tvVerifyEmailDesc.text = getString(R.string.lbl_verify_email_desc, pendingEmail)
        binding.etVerificationCode.setText("")
        binding.tilVerificationCode.error = null

        binding.cardRegisterContent.visibility = View.GONE
        binding.layoutVerifyCodeStep.visibility = View.VISIBLE

        cooldownManager.startCooldown(CooldownManager.KEY_VERIFY_EMAIL)
        startResendCountdown()

        lifecycleScope.launch {
            val result = EmailService.sendVerificationCode(
                context = this@RegisterActivity,
                toEmail = pendingEmail,
                code = generatedCode
            )
            if (result.sentOverEmail) {
                AppFeedback.showSuccess(
                    binding.root,
                    getString(R.string.msg_code_sent_email, pendingEmail)
                )
            } else if (!result.errorMessage.isNullOrBlank()) {
                AppFeedback.showError(binding.root, "Email error: ${result.errorMessage}")
            } else {
                AppFeedback.showInfo(
                    binding.root,
                    getString(R.string.msg_code_sent_demo, pendingEmail, generatedCode)
                )
            }
        }
    }

    private fun resendVerificationCode() {
        val remaining = cooldownManager.getRemainingSeconds(CooldownManager.KEY_VERIFY_EMAIL)
        if (remaining > 0) {
            AppFeedback.showInfo(binding.root, getString(R.string.msg_wait_cooldown, remaining))
            return
        }
        sendCodeAndShowVerifyStep()
    }

    private fun startResendCountdown() {
        resendTimer?.cancel()
        resendTimer = cooldownManager.startTimer(
            key = CooldownManager.KEY_VERIFY_EMAIL,
            onTick = { secondsLeft ->
                binding.btnResendCode.isEnabled = false
                binding.btnResendCode.text = getString(R.string.btn_resend_in, secondsLeft)
            },
            onFinish = {
                binding.btnResendCode.isEnabled = true
                binding.btnResendCode.text = getString(R.string.btn_resend_email)
            }
        )
    }

    private fun verifyCodeAndCreateAccount() {
        val entered = binding.etVerificationCode.text?.toString()?.trim().orEmpty()
        if (entered != generatedCode) {
            binding.tilVerificationCode.error = getString(R.string.err_invalid_code)
            return
        }

        binding.btnVerifyCode.isEnabled = false
        lifecycleScope.launch {
            val result = BookAppRepository.registerVerifiedUser(
                context = this@RegisterActivity,
                fullName = pendingFullName,
                email = pendingEmail,
                phone = pendingPhone,
                password = pendingPassword
            )
            binding.btnVerifyCode.isEnabled = true

            result.onSuccess { user ->
                sessionManager.saveUserSession(user, enableBiometric = false)
                navigateToHome()
            }.onFailure { err ->
                AppFeedback.showError(binding.root, err.localizedMessage ?: "Registration failed")
            }
        }
    }

    private fun showFormStep() {
        binding.layoutVerifyCodeStep.visibility = View.GONE
        binding.cardRegisterContent.visibility = View.VISIBLE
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

    override fun onDestroy() {
        resendTimer?.cancel()
        super.onDestroy()
    }
}
