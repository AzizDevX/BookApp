package com.example.book.model

data class User(
    val id: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val profileImageUrl: String = "",
    val profileImagePublicId: String = "",
    val profileImageDeleteToken: String = "",
    val gender: String = "",
    val dateOfBirth: String = "",
    val isGoogleLinked: Boolean = false,
    val isBiometricEnabled: Boolean = false
)

data class Book(
    val id: String = "",
    val title: String = "",
    val author: String = "",
    val price: Double = 0.0,
    val coverUrl: String = "",
    val description: String = "",
    val category: String = "",
    val pages: Int = 0,
    val language: String = "FR",
    val rating: Float = 0f,
    val stockQuantity: Int = 0,
    val inStock: Boolean = false
) {
    fun categoriesList(): List<String> =
        category.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun matchesCategory(target: String): Boolean {
        if (target.isBlank() || target.equals("ALL", ignoreCase = true)) return true
        return categoriesList().any { it.equals(target.trim(), ignoreCase = true) }
    }
}

data class CartItem(
    val book: Book,
    var quantity: Int = 1
) {
    val totalPrice: Double get() = book.price * quantity
}

enum class OrderStatus {
    PENDING,          // En attente
    PROCESSING,       // En préparation
    SHIPPED,          // Expédiée
    OUT_FOR_DELIVERY, // En cours de livraison
    DELIVERED,        // Livrée (admin marks as delivered -> synchronized)
    CANCELLED         // Annulée
}

data class Order(
    val id: String = "",
    val orderNumber: String = "",
    val items: List<CartItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val deliveryFee: Double = 7.0,
    val status: OrderStatus = OrderStatus.PENDING,
    val deliveryAddress: String = "",
    val recipientName: String = "",
    val recipientPhone: String = "",
    val paymentMethod: String = "CASH_ON_DELIVERY",
    val createdAt: Long = System.currentTimeMillis()
)

data class Address(
    val id: String = "",
    val label: String = "Home",
    val fullName: String = "",
    val phone: String = "",
    val street: String = "",
    val city: String = "",
    val governorate: String = "",
    val country: String = "Tunisia",
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun formattedSummary(): String = "$street, $city, $governorate, $country"
}
