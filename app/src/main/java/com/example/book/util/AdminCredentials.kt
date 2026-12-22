package com.example.book.util

object AdminCredentials {
    const val EMAIL = "admin@bookapp.com"
    const val PASSWORD = "Admin123!"

    fun isAdminEmail(email: String): Boolean =
        email.trim().equals(EMAIL, ignoreCase = true)

    fun matches(email: String, password: String): Boolean =
        isAdminEmail(email) && password == PASSWORD
}
