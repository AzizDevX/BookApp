package com.example.book.ui.profile

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.util.Patterns
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityEditProfileBinding
import com.example.book.model.User
import com.example.book.ui.auth.ForgotPasswordActivity
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CloudinaryHelper
import com.example.book.util.CooldownManager
import com.example.book.util.CountryPhoneSpec
import com.example.book.util.EmailService
import com.example.book.util.PhoneCountryHelper
import com.example.book.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.util.Calendar

class EditProfileActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityEditProfileBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var cooldownManager: CooldownManager
    private lateinit var currentUser: User
    private var selectedCountry: CountryPhoneSpec = PhoneCountryHelper.DEFAULT_TUNISIA

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            uploadNewProfilePhoto(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEditProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarEditProfile)

        sessionManager = SessionManager(this)
        cooldownManager = CooldownManager(this)
        currentUser = sessionManager.getCurrentUser()

        binding.toolbarEditProfile.setNavigationOnClickListener { finish() }
        setupCountryPhonePicker()
        populateFields(currentUser)
        setupListeners()
        refreshFromRoom()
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

    private fun refreshFromRoom() {
        val uid = currentUser.id
        if (uid.isBlank()) return
        lifecycleScope.launch {
            BookAppRepository.getUserProfile(this@EditProfileActivity, uid)?.let { roomUser ->
                currentUser = roomUser
                sessionManager.saveUserSession(roomUser, enableBiometric = roomUser.isBiometricEnabled)
                populateFields(roomUser)
            }
        }
    }

    private fun populateFields(user: User) {
        binding.etFullName.setText(user.fullName)
        binding.etEmail.setText(user.email)
        val (country, localPhone) = PhoneCountryHelper.parseStoredPhone(user.phone)
        selectedCountry = country
        binding.actvCountryCode.setText(country.shortDisplay(), false)
        applyCountryPhoneRules(country)
        binding.etPhone.setText(localPhone)
        binding.etDob.setText(user.dateOfBirth)

        when (user.gender.lowercase()) {
            "male" -> binding.toggleGender.check(R.id.btn_gender_male)
            "female" -> binding.toggleGender.check(R.id.btn_gender_female)
            "other" -> binding.toggleGender.check(R.id.btn_gender_other)
        }

        binding.tvGoogleStatus.text = if (user.isGoogleLinked) {
            getString(R.string.lbl_connected)
        } else {
            getString(R.string.lbl_not_connected)
        }

        loadAvatar(user.profileImageUrl)
    }

    private fun loadAvatar(url: String) {
        if (url.isNotBlank()) {
            Glide.with(this)
                .load(url)
                .placeholder(R.drawable.ic_profile)
                .error(R.drawable.ic_profile)
                .circleCrop()
                .into(binding.ivEditAvatar)
        } else {
            binding.ivEditAvatar.setImageResource(R.drawable.ic_profile)
        }
    }

    private fun setupListeners() {
        binding.etPhone.doAfterTextChanged { binding.tilPhone.error = null }
        binding.btnChangePhoto.setOnClickListener { showPhotoOptionsDialog() }
        binding.ivEditAvatar.setOnClickListener { showPhotoOptionsDialog() }

        binding.etDob.setOnClickListener { showDatePicker() }
        binding.tilDob.setEndIconOnClickListener { showDatePicker() }

        binding.rowChangePassword.setOnClickListener {
            val remaining = cooldownManager.getRemainingSeconds(CooldownManager.KEY_RESET_PASSWORD)
            if (remaining > 0) {
                AppFeedback.showInfo(binding.root, getString(R.string.msg_wait_cooldown, remaining))
                return@setOnClickListener
            }

            val email = binding.etEmail.text?.toString()?.trim().orEmpty()
            if (email.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.tilEmail.error = getString(R.string.err_invalid_email)
                return@setOnClickListener
            }

            cooldownManager.startCooldown(CooldownManager.KEY_RESET_PASSWORD)
            val resetCode = (100000..999999).random().toString()
            lifecycleScope.launch {
                val sendResult = EmailService.sendPasswordReset(
                    context = this@EditProfileActivity,
                    toEmail = email,
                    code = resetCode
                )
                if (sendResult.sentOverEmail) {
                    AppFeedback.showSuccess(binding.root, getString(R.string.msg_reset_sent))
                } else if (!sendResult.errorMessage.isNullOrBlank()) {
                    AppFeedback.showError(binding.root, "Email error: ${sendResult.errorMessage}")
                } else {
                    AppFeedback.showInfo(
                        binding.root,
                        getString(R.string.msg_reset_code_demo, email, resetCode)
                    )
                }
                startActivity(
                    Intent(this@EditProfileActivity, ForgotPasswordActivity::class.java).apply {
                        putExtra(ForgotPasswordActivity.EXTRA_EMAIL, email)
                        putExtra(ForgotPasswordActivity.EXTRA_EXPECTED_CODE, resetCode)
                    }
                )
            }
        }

        binding.btnSaveChanges.setOnClickListener { saveProfileChanges() }
    }

    private fun showPhotoOptionsDialog() {
        val options = if (currentUser.profileImageUrl.isNotBlank()) {
            arrayOf(getString(R.string.lbl_choose_from_gallery), getString(R.string.lbl_remove_photo))
        } else {
            arrayOf(getString(R.string.lbl_choose_from_gallery))
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.lbl_change_photo))
            .setItems(options) { _, which ->
                if (which == 0) {
                    pickImageLauncher.launch("image/*")
                } else {
                    clearProfilePhoto()
                }
            }
            .show()
    }

    private fun uploadNewProfilePhoto(uri: Uri) {
        AppFeedback.showInfo(binding.root, getString(R.string.msg_uploading_photo))
        binding.btnChangePhoto.isEnabled = false
        binding.btnSaveChanges.isEnabled = false

        val oldDeleteToken = currentUser.profileImageDeleteToken

        lifecycleScope.launch {
            val uploadResult = CloudinaryHelper.uploadImage(this@EditProfileActivity, uri)
            binding.btnChangePhoto.isEnabled = true
            binding.btnSaveChanges.isEnabled = true

            uploadResult.onSuccess { uploaded ->
                val updatedUser = currentUser.copy(
                    profileImageUrl = uploaded.secureUrl,
                    profileImagePublicId = uploaded.publicId,
                    profileImageDeleteToken = uploaded.deleteToken
                )
                BookAppRepository.saveUserProfile(this@EditProfileActivity, updatedUser)
                BookAppRepository.deleteOldAvatar(oldDeleteToken)

                currentUser = updatedUser
                sessionManager.saveUserSession(updatedUser, enableBiometric = updatedUser.isBiometricEnabled)
                loadAvatar(uploaded.secureUrl)
                AppFeedback.showSuccess(binding.root, getString(R.string.msg_photo_updated))
            }.onFailure { err ->
                AppFeedback.showError(binding.root, err.localizedMessage ?: "Upload failed")
            }
        }
    }

    private fun clearProfilePhoto() {
        val oldDeleteToken = currentUser.profileImageDeleteToken

        val updatedUser = currentUser.copy(
            profileImageUrl = "",
            profileImagePublicId = "",
            profileImageDeleteToken = ""
        )

        lifecycleScope.launch {
            BookAppRepository.saveUserProfile(this@EditProfileActivity, updatedUser)
            BookAppRepository.deleteOldAvatar(oldDeleteToken)

            currentUser = updatedUser
            sessionManager.saveUserSession(updatedUser, enableBiometric = updatedUser.isBiometricEnabled)
            loadAvatar("")
            AppFeedback.showSuccess(binding.root, getString(R.string.msg_photo_removed))
        }
    }

    private fun showDatePicker() {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, year, month, day ->
                val formatted = String.format("%04d-%02d-%02d", year, month + 1, day)
                binding.etDob.setText(formatted)
            },
            cal.get(Calendar.YEAR) - 20,
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun saveProfileChanges() {
        val fullName = binding.etFullName.text?.toString()?.trim().orEmpty()
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        val phone = binding.etPhone.text?.toString()?.trim().orEmpty()
        val dob = binding.etDob.text?.toString()?.trim().orEmpty()

        if (fullName.isEmpty()) {
            binding.tilFullName.error = getString(R.string.err_field_required)
            return
        }
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.error = getString(R.string.err_invalid_email)
            return
        }

        val formattedPhone = if (phone.isNotEmpty()) {
            PhoneCountryHelper.validateAndFormat(selectedCountry, phone) ?: run {
                binding.tilPhone.error = getString(
                    R.string.err_invalid_phone,
                    selectedCountry.name,
                    selectedCountry.example
                )
                return
            }
        } else {
            ""
        }

        val gender = when (binding.toggleGender.checkedButtonId) {
            R.id.btn_gender_male -> "Male"
            R.id.btn_gender_female -> "Female"
            R.id.btn_gender_other -> "Other"
            else -> currentUser.gender
        }

        val updatedUser = currentUser.copy(
            fullName = fullName,
            email = email,
            phone = formattedPhone,
            gender = gender,
            dateOfBirth = dob
        )

        binding.btnSaveChanges.isEnabled = false
        lifecycleScope.launch {
            val result = BookAppRepository.saveUserProfile(this@EditProfileActivity, updatedUser)
            binding.btnSaveChanges.isEnabled = true
            result.onSuccess {
                currentUser = updatedUser
                sessionManager.saveUserSession(updatedUser, enableBiometric = updatedUser.isBiometricEnabled)
                AppFeedback.showSuccess(binding.root, getString(R.string.msg_profile_saved))
                Handler(Looper.getMainLooper()).postDelayed({ finish() }, 900)
            }.onFailure { err ->
                AppFeedback.showError(binding.root, err.localizedMessage ?: "Failed to save profile")
            }
        }
    }
}
