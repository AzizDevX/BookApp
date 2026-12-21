package com.example.book.ui.profile

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityAddAddressBinding
import com.example.book.model.Address
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CountryPhoneSpec
import com.example.book.util.PhoneCountryHelper
import com.example.book.util.SessionManager
import kotlinx.coroutines.launch

class AddAddressActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityAddAddressBinding
    private var editingAddressId: String = ""
    private var existingCreatedAt: Long = 0L
    private var selectedCountry: CountryPhoneSpec = PhoneCountryHelper.DEFAULT_TUNISIA

    private val mapPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val street = result.data?.getStringExtra(MapPickerActivity.EXTRA_STREET).orEmpty()
            val city = result.data?.getStringExtra(MapPickerActivity.EXTRA_CITY).orEmpty()
            val gov = result.data?.getStringExtra(MapPickerActivity.EXTRA_GOVERNORATE).orEmpty()

            if (street.isNotBlank()) binding.etAddressStreet.setText(street)
            if (city.isNotBlank()) binding.etAddressCity.setText(city)
            if (gov.isNotBlank() && gov in TUNISIA_GOVERNORATES) {
                binding.actvGovernorate.setText(gov, false)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddAddressBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarAddAddress)

        binding.toolbarAddAddress.setNavigationOnClickListener { finish() }

        setupGovernoratesDropdown()
        setupCountryPhonePicker()
        populateInitialData()
        setupListeners()
    }

    private fun setupCountryPhonePicker() {
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            PhoneCountryHelper.COUNTRIES
        )
        binding.actvAddressCountryCode.setAdapter(adapter)
        binding.actvAddressCountryCode.setText(selectedCountry.shortDisplay(), false)
        applyCountryPhoneRules(selectedCountry)

        binding.actvAddressCountryCode.setOnItemClickListener { _, _, position, _ ->
            selectedCountry = PhoneCountryHelper.COUNTRIES[position]
            binding.tilAddressPhone.error = null
            applyCountryPhoneRules(selectedCountry)
        }
    }

    private fun applyCountryPhoneRules(country: CountryPhoneSpec) {
        binding.tilAddressPhone.helperText = null
        binding.etAddressPhone.filters = arrayOf(InputFilter.LengthFilter(country.maxDigits + 3))
    }

    private fun setupGovernoratesDropdown() {
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            TUNISIA_GOVERNORATES
        )
        binding.actvGovernorate.setAdapter(adapter)
    }

    private fun populateInitialData() {
        editingAddressId = intent.getStringExtra(EXTRA_ADDRESS_ID).orEmpty()
        existingCreatedAt = intent.getLongExtra(EXTRA_CREATED_AT, 0L)

        if (editingAddressId.isNotBlank()) {
            binding.toolbarAddAddress.title = getString(R.string.lbl_edit_address)
            val label = intent.getStringExtra(EXTRA_LABEL) ?: "Home"
            when (label.lowercase()) {
                "work" -> binding.toggleAddressType.check(R.id.btn_type_work)
                "other" -> binding.toggleAddressType.check(R.id.btn_type_other)
                else -> binding.toggleAddressType.check(R.id.btn_type_home)
            }
            binding.etAddressName.setText(intent.getStringExtra(EXTRA_FULL_NAME))
            val (country, localPhone) = PhoneCountryHelper.parseStoredPhone(
                intent.getStringExtra(EXTRA_PHONE).orEmpty()
            )
            selectedCountry = country
            binding.actvAddressCountryCode.setText(country.shortDisplay(), false)
            applyCountryPhoneRules(country)
            binding.etAddressPhone.setText(localPhone)
            binding.etAddressStreet.setText(intent.getStringExtra(EXTRA_STREET))
            binding.etAddressCity.setText(intent.getStringExtra(EXTRA_CITY))
            binding.actvGovernorate.setText(intent.getStringExtra(EXTRA_GOVERNORATE), false)
            binding.cbDefaultAddress.isChecked = intent.getBooleanExtra(EXTRA_IS_DEFAULT, false)
        } else {
            val user = SessionManager(this).getCurrentUser()
            binding.etAddressName.setText(user.fullName)
            val (country, localPhone) = PhoneCountryHelper.parseStoredPhone(user.phone)
            selectedCountry = country
            binding.actvAddressCountryCode.setText(country.shortDisplay(), false)
            applyCountryPhoneRules(country)
            binding.etAddressPhone.setText(localPhone)
        }
    }

    private fun setupListeners() {
        binding.etAddressName.doAfterTextChanged { binding.tilAddressName.error = null }
        binding.etAddressPhone.doAfterTextChanged { binding.tilAddressPhone.error = null }
        binding.etAddressStreet.doAfterTextChanged { binding.tilAddressStreet.error = null }
        binding.etAddressCity.doAfterTextChanged { binding.tilAddressCity.error = null }
        binding.actvGovernorate.setOnItemClickListener { _, _, _, _ ->
            binding.tilAddressGovernorate.error = null
        }

        binding.btnPickGpsMap.setOnClickListener {
            mapPickerLauncher.launch(Intent(this, MapPickerActivity::class.java))
        }

        binding.btnSaveAddress.setOnClickListener { saveAddress() }
    }

    private fun saveAddress() {
        val fullName = binding.etAddressName.text?.toString()?.trim().orEmpty()
        val phone = binding.etAddressPhone.text?.toString()?.trim().orEmpty()
        val street = binding.etAddressStreet.text?.toString()?.trim().orEmpty()
        val city = binding.etAddressCity.text?.toString()?.trim().orEmpty()
        val governorate = binding.actvGovernorate.text?.toString()?.trim().orEmpty()

        var valid = true
        if (fullName.isEmpty()) {
            binding.tilAddressName.error = getString(R.string.err_field_required)
            valid = false
        }
        val formattedPhone = PhoneCountryHelper.validateAndFormat(selectedCountry, phone)
        if (phone.isEmpty()) {
            binding.tilAddressPhone.error = getString(R.string.err_field_required)
            valid = false
        } else if (formattedPhone == null) {
            binding.tilAddressPhone.error = getString(
                R.string.err_invalid_phone,
                selectedCountry.name,
                selectedCountry.example
            )
            valid = false
        }
        if (street.isEmpty()) {
            binding.tilAddressStreet.error = getString(R.string.err_field_required)
            valid = false
        }
        if (city.isEmpty()) {
            binding.tilAddressCity.error = getString(R.string.err_field_required)
            valid = false
        }
        if (governorate.isEmpty() || governorate !in TUNISIA_GOVERNORATES) {
            binding.tilAddressGovernorate.error = getString(R.string.err_select_governorate)
            valid = false
        }
        if (!valid) return

        val label = when (binding.toggleAddressType.checkedButtonId) {
            R.id.btn_type_work -> "Work"
            R.id.btn_type_other -> "Other"
            else -> "Home"
        }

        val uid = SessionManager(this).getCurrentUser().id
        if (uid.isBlank()) return

        val address = Address(
            id = editingAddressId,
            label = label,
            fullName = fullName,
            phone = formattedPhone ?: phone,
            street = street,
            city = city,
            governorate = governorate,
            country = "Tunisia",
            isDefault = binding.cbDefaultAddress.isChecked,
            createdAt = existingCreatedAt
        )

        binding.btnSaveAddress.isEnabled = false
        lifecycleScope.launch {
            BookAppRepository.saveAddress(this@AddAddressActivity, uid, address)
                .onSuccess {
                    AppFeedback.showSuccess(binding.root, getString(R.string.msg_address_saved))
                    Handler(Looper.getMainLooper()).postDelayed({ finish() }, 700)
                }
                .onFailure { err ->
                    binding.btnSaveAddress.isEnabled = true
                    AppFeedback.showError(binding.root, err.localizedMessage ?: "Failed to save address")
                }
        }
    }

    companion object {
        const val EXTRA_ADDRESS_ID = "extra_address_id"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_FULL_NAME = "extra_full_name"
        const val EXTRA_PHONE = "extra_phone"
        const val EXTRA_STREET = "extra_street"
        const val EXTRA_CITY = "extra_city"
        const val EXTRA_GOVERNORATE = "extra_governorate"
        const val EXTRA_IS_DEFAULT = "extra_is_default"
        const val EXTRA_CREATED_AT = "extra_created_at"

        val TUNISIA_GOVERNORATES = listOf(
            "Tunis", "Ariana", "Ben Arous", "Manouba",
            "Nabeul", "Zaghouan", "Bizerte", "Béja",
            "Jendouba", "Kef", "Siliana", "Sousse",
            "Monastir", "Mahdia", "Sfax", "Kairouan",
            "Kasserine", "Sidi Bouzid", "Gabès", "Médenine",
            "Tataouine", "Gafsa", "Tozeur", "Kebili"
        )
    }
}
