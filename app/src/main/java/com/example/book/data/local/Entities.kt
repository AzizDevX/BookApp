package com.example.book.data.local

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.book.model.Address
import com.example.book.model.Book
import com.example.book.model.CartItem
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import com.example.book.model.User

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val email: String,
    val passwordHash: String = "",
    val phone: String = "",
    val profileImageUrl: String = "",
    val profileImagePublicId: String = "",
    val profileImageDeleteToken: String = "",
    val gender: String = "",
    val dateOfBirth: String = "",
    val isGoogleLinked: Boolean = false,
    val isBiometricEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toModel(): User = User(
        id = id,
        fullName = fullName,
        email = email,
        phone = phone,
        profileImageUrl = profileImageUrl,
        profileImagePublicId = profileImagePublicId,
        profileImageDeleteToken = profileImageDeleteToken,
        gender = gender,
        dateOfBirth = dateOfBirth,
        isGoogleLinked = isGoogleLinked,
        isBiometricEnabled = isBiometricEnabled
    )
}

@Entity(tableName = "addresses")
data class AddressEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val label: String = "Home",
    val fullName: String,
    val phone: String,
    val street: String,
    val city: String,
    val governorate: String,
    val country: String = "Tunisia",
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toModel(): Address = Address(
        id = id,
        label = label,
        fullName = fullName,
        phone = phone,
        street = street,
        city = city,
        governorate = governorate,
        country = country,
        isDefault = isDefault,
        createdAt = createdAt
    )
}

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val price: Double,
    val coverUrl: String = "",
    val description: String = "",
    val category: String = "",
    val pages: Int = 0,
    val language: String = "FR",
    val rating: Float = 4.5f,
    @ColumnInfo(defaultValue = "0") val stockQuantity: Int = 0,
    val inStock: Boolean = false
) {
    fun toModel(): Book = Book(
        id = id,
        title = title,
        author = author,
        price = price,
        coverUrl = coverUrl,
        description = description,
        category = category,
        pages = pages,
        language = language,
        rating = rating,
        stockQuantity = stockQuantity,
        inStock = stockQuantity > 0
    )

    companion object {
        fun fromModel(book: Book) = BookEntity(
            id = book.id,
            title = book.title,
            author = book.author,
            price = book.price,
            coverUrl = book.coverUrl,
            description = book.description,
            category = book.category,
            pages = book.pages,
            language = book.language,
            rating = book.rating,
            stockQuantity = book.stockQuantity.coerceAtLeast(0),
            inStock = book.stockQuantity > 0
        )
    }
}

@Entity(
    tableName = "favorites",
    primaryKeys = ["userId", "bookId"]
)
data class FavoriteEntity(
    val userId: String,
    val bookId: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cart_items",
    primaryKeys = ["userId", "bookId"]
)
data class CartItemEntity(
    val userId: String,
    val bookId: String,
    val quantity: Int = 1,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "orders")
data class OrderEntity(
    @PrimaryKey val id: String,
    val orderNumber: String,
    val userId: String,
    val totalAmount: Double,
    val deliveryFee: Double = 7.0,
    val status: String = OrderStatus.PENDING.name,
    val deliveryAddress: String,
    val recipientName: String,
    val recipientPhone: String,
    val paymentMethod: String = "CASH_ON_DELIVERY",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toModel(): Order = Order(
        id = id,
        orderNumber = orderNumber,
        totalAmount = totalAmount,
        deliveryFee = deliveryFee,
        status = runCatching { OrderStatus.valueOf(status) }.getOrDefault(OrderStatus.PENDING),
        deliveryAddress = deliveryAddress,
        recipientName = recipientName,
        recipientPhone = recipientPhone,
        paymentMethod = paymentMethod,
        createdAt = createdAt
    )
}

@Entity(
    tableName = "order_items",
    primaryKeys = ["orderId", "bookId"],
    indices = [Index(value = ["orderId"])],
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class OrderItemEntity(
    val orderId: String,
    val bookId: String,
    val title: String,
    val author: String,
    val category: String,
    val unitPrice: Double,
    val quantity: Int
) {
    fun toCartItem() = CartItem(
        book = Book(
            id = bookId,
            title = title,
            author = author,
            price = unitPrice,
            category = category
        ),
        quantity = quantity
    )
}

@Entity(tableName = "sales_report_history")
data class SalesReportEntity(
    @PrimaryKey val id: String,
    val grouping: String,
    val targetKey: String,
    val targetLabel: String,
    val startDate: Long,
    val endDate: Long,
    val createdAt: Long,
    val totalSales: Double,
    val totalUnits: Int,
    val orderCount: Int
)

@Entity(
    tableName = "sales_report_rows",
    primaryKeys = ["reportId", "rowKey"],
    indices = [Index(value = ["reportId"])],
    foreignKeys = [
        ForeignKey(
            entity = SalesReportEntity::class,
            parentColumns = ["id"],
            childColumns = ["reportId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SalesReportRowEntity(
    val reportId: String,
    val rowKey: String,
    val label: String,
    val quantity: Int,
    val orderCount: Int,
    val sales: Double
)
