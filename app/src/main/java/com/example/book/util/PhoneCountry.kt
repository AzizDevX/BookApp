package com.example.book.util

data class CountryPhoneSpec(
    val iso: String,
    val flag: String,
    val name: String,
    val dialCode: String,
    val minDigits: Int,
    val maxDigits: Int,
    val example: String
) {
    fun shortDisplay(): String = "$flag $dialCode"
    fun dropdownDisplay(): String = "$flag $name ($dialCode)"
    override fun toString(): String = shortDisplay()
}

object PhoneCountryHelper {

    val COUNTRIES = listOf(
        CountryPhoneSpec("TN", "🇹🇳", "Tunisia", "+216", 8, 8, "55 123 456"),
        CountryPhoneSpec("FR", "🇫🇷", "France", "+33", 9, 9, "6 12 34 56 78"),
        CountryPhoneSpec("DZ", "🇩🇿", "Algeria", "+213", 9, 9, "551 23 45 67"),
        CountryPhoneSpec("MA", "🇲🇦", "Morocco", "+212", 9, 9, "612 34 56 78"),
        CountryPhoneSpec("LY", "🇱🇾", "Libya", "+218", 9, 9, "91 234 5678"),
        CountryPhoneSpec("EG", "🇪🇬", "Egypt", "+20", 10, 10, "100 123 4567"),
        CountryPhoneSpec("IT", "🇮🇹", "Italy", "+39", 9, 10, "312 345 6789"),
        CountryPhoneSpec("DE", "🇩🇪", "Germany", "+49", 10, 11, "151 2345 6789"),
        CountryPhoneSpec("GB", "🇬🇧", "UK", "+44", 10, 10, "7400 123456"),
        CountryPhoneSpec("US", "🇺🇸", "USA / Canada", "+1", 10, 10, "202 555 0143")
    )

    val DEFAULT_TUNISIA: CountryPhoneSpec get() = COUNTRIES.first()

    /**
     * Validates the local number against the selected country rules and returns
     * the normalized E.164 number (e.g. "+21655123456"), or null if invalid.
     */
    fun validateAndFormat(country: CountryPhoneSpec, rawInput: String): String? {
        var digits = rawInput.filter { it.isDigit() }
        // Strip leading 0 for countries where national format uses a trunk 0 (e.g. FR/DZ/MA/UK)
        if (country.iso != "TN" && digits.startsWith("0") && digits.length == country.maxDigits + 1) {
            digits = digits.drop(1)
        }
        if (digits.length !in country.minDigits..country.maxDigits) return null

        // Tunisia mobile/landline numbers start with 2, 3, 4, 5, 7, or 9
        if (country.iso == "TN" && digits.first() !in listOf('2', '3', '4', '5', '7', '9')) {
            return null
        }

        return "${country.dialCode}$digits"
    }

    /**
     * Splits a stored E.164 phone number (e.g. "+21655123456") into its matching
     * [CountryPhoneSpec] and local number without dial code. Defaults to Tunisia (+216).
     */
    fun parseStoredPhone(storedPhone: String): Pair<CountryPhoneSpec, String> {
        val cleaned = storedPhone.trim().replace(" ", "").replace("-", "")
        if (cleaned.startsWith("+")) {
            val matched = COUNTRIES
                .sortedByDescending { it.dialCode.length }
                .firstOrNull { cleaned.startsWith(it.dialCode) }
            if (matched != null) {
                return matched to cleaned.removePrefix(matched.dialCode)
            }
        }
        return DEFAULT_TUNISIA to storedPhone.trim()
    }
}
