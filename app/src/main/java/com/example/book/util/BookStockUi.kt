package com.example.book.util

import com.example.book.R
import com.google.android.material.button.MaterialButton

fun MaterialButton.setStockAvailability(stockQuantity: Int, availableText: Int = R.string.lbl_add_to_cart) {
    val available = stockQuantity > 0
    isEnabled = available
    setText(if (available) availableText else R.string.lbl_out_of_stock)
}
