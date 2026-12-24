package com.example.book.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class CartItemWithBook(
    @Embedded val book: BookEntity,
    val quantity: Int
)

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("SELECT * FROM users WHERE id = :uid LIMIT 1")
    suspend fun getUserById(uid: String): UserEntity?

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getUserByEmail(email: String): UserEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM users WHERE LOWER(email) = LOWER(:email))")
    suspend fun emailExists(email: String): Boolean

    @Query("SELECT * FROM users WHERE isBiometricEnabled = 1")
    suspend fun getBiometricEnabledUsers(): List<UserEntity>

    @Query("SELECT * FROM users ORDER BY createdAt DESC")
    suspend fun getAllUsersOnce(): List<UserEntity>

    @Query("SELECT * FROM users ORDER BY createdAt DESC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("DELETE FROM addresses WHERE userId = :userId")
    suspend fun deleteAddressesForUser(userId: String)

    @Query("DELETE FROM favorites WHERE userId = :userId")
    suspend fun deleteFavoritesForUser(userId: String)

    @Query("DELETE FROM cart_items WHERE userId = :userId")
    suspend fun deleteCartItemsForUser(userId: String)

    @Query("DELETE FROM orders WHERE userId = :userId")
    suspend fun deleteOrdersForUser(userId: String)

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteUser(userId: String)

    @Transaction
    suspend fun deleteUserAndRelatedData(userId: String) {
        deleteAddressesForUser(userId)
        deleteFavoritesForUser(userId)
        deleteCartItemsForUser(userId)
        deleteOrdersForUser(userId)
        deleteUser(userId)
    }
}

@Dao
interface AddressDao {
    @Query("SELECT * FROM addresses WHERE userId = :userId ORDER BY isDefault DESC, createdAt DESC")
    fun observeAddresses(userId: String): Flow<List<AddressEntity>>

    @Query("SELECT * FROM addresses WHERE userId = :userId ORDER BY isDefault DESC, createdAt DESC")
    suspend fun getAddressesOnce(userId: String): List<AddressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAddress(address: AddressEntity)

    @Query("UPDATE addresses SET isDefault = 0 WHERE userId = :userId")
    suspend fun clearDefaultForUser(userId: String)

    @Query("UPDATE addresses SET isDefault = 1 WHERE userId = :userId AND id = :addressId")
    suspend fun markAsDefault(userId: String, addressId: String)

    @Query("DELETE FROM addresses WHERE userId = :userId AND id = :addressId")
    suspend fun deleteAddressById(userId: String, addressId: String)

    @Transaction
    suspend fun saveAddressAtomic(userId: String, address: AddressEntity): String {
        val existing = getAddressesOnce(userId)
        val shouldBeDefault = address.isDefault || existing.isEmpty() ||
            (existing.size == 1 && existing.first().id == address.id)
        if (shouldBeDefault) {
            clearDefaultForUser(userId)
        }
        upsertAddress(address.copy(isDefault = shouldBeDefault))
        return address.id
    }

    @Transaction
    suspend fun setDefaultAtomic(userId: String, addressId: String) {
        clearDefaultForUser(userId)
        markAsDefault(userId, addressId)
    }

    @Transaction
    suspend fun deleteAddressAtomic(userId: String, addressId: String) {
        val existing = getAddressesOnce(userId)
        val wasDefault = existing.firstOrNull { it.id == addressId }?.isDefault ?: false
        deleteAddressById(userId, addressId)
        if (wasDefault) {
            val remaining = getAddressesOnce(userId)
            remaining.firstOrNull()?.let { nextDefault ->
                markAsDefault(userId, nextDefault.id)
            }
        }
    }
}

@Dao
interface BookDao {
    @Query("SELECT * FROM books")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books")
    suspend fun getAllBooksOnce(): List<BookEntity>

    @Query("SELECT COUNT(*) FROM books")
    suspend fun countBooks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBooks(books: List<BookEntity>)

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    suspend fun getBookById(bookId: String): BookEntity?

    @Query(
        """
        UPDATE books
        SET stockQuantity = stockQuantity - :quantity,
            inStock = CASE WHEN stockQuantity - :quantity > 0 THEN 1 ELSE 0 END
        WHERE id = :bookId AND stockQuantity >= :quantity
        """
    )
    suspend fun decrementStockIfAvailable(bookId: String, quantity: Int): Int

    @Query(
        """
        UPDATE books
        SET stockQuantity = stockQuantity + :quantity, inStock = 1
        WHERE id = :bookId
        """
    )
    suspend fun restoreStock(bookId: String, quantity: Int): Int

    @Query("DELETE FROM favorites WHERE bookId = :bookId")
    suspend fun deleteFavoritesForBook(bookId: String)

    @Query("DELETE FROM cart_items WHERE bookId = :bookId")
    suspend fun deleteCartItemsForBook(bookId: String)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBook(bookId: String)

    @Transaction
    suspend fun deleteBookAndReferences(bookId: String) {
        deleteFavoritesForBook(bookId)
        deleteCartItemsForBook(bookId)
        deleteBook(bookId)
    }
}

@Dao
interface FavoriteDao {
    @Query(
        """
        SELECT b.* FROM books b
        INNER JOIN favorites f ON b.id = f.bookId
        WHERE f.userId = :userId
        ORDER BY f.addedAt DESC
        """
    )
    fun observeFavoriteBooks(userId: String): Flow<List<BookEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE userId = :userId AND bookId = :bookId")
    suspend fun removeFavorite(userId: String, bookId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE userId = :userId AND bookId = :bookId)")
    suspend fun isFavorite(userId: String, bookId: String): Boolean
}

@Dao
interface CartDao {
    @Query(
        """
        SELECT b.*, c.quantity FROM books b
        INNER JOIN cart_items c ON b.id = c.bookId
        WHERE c.userId = :userId
        ORDER BY c.addedAt DESC
        """
    )
    fun observeCartItems(userId: String): Flow<List<CartItemWithBook>>

    @Query("SELECT * FROM cart_items WHERE userId = :userId AND bookId = :bookId LIMIT 1")
    suspend fun getCartItem(userId: String, bookId: String): CartItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCartItem(item: CartItemEntity)

    @Query("DELETE FROM cart_items WHERE userId = :userId AND bookId = :bookId")
    suspend fun removeCartItem(userId: String, bookId: String)

    @Query("DELETE FROM cart_items WHERE userId = :userId")
    suspend fun clearCart(userId: String)
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM orders ORDER BY createdAt DESC")
    fun observeAllOrders(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders ORDER BY createdAt DESC")
    suspend fun getAllOrdersOnce(): List<OrderEntity>

    @Query("SELECT * FROM orders WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeOrders(userId: String): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders WHERE id = :orderId LIMIT 1")
    suspend fun getOrderById(orderId: String): OrderEntity?

    @Query("SELECT COUNT(*) FROM orders WHERE userId = :userId")
    suspend fun countOrdersForUser(userId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: OrderEntity)

    @Query("DELETE FROM orders WHERE id = :orderId")
    suspend fun deleteOrderById(orderId: String)

    @Update
    suspend fun updateOrder(order: OrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrderItems(items: List<OrderItemEntity>)

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    suspend fun getOrderItems(orderId: String): List<OrderItemEntity>

    @Query("SELECT * FROM order_items")
    suspend fun getAllOrderItems(): List<OrderItemEntity>
}

@Dao
interface SalesReportDao {
    @Query("SELECT * FROM sales_report_history ORDER BY createdAt DESC")
    fun observeReports(): Flow<List<SalesReportEntity>>

    @Query("SELECT * FROM sales_report_rows WHERE reportId = :reportId ORDER BY sales DESC")
    suspend fun getReportRows(reportId: String): List<SalesReportRowEntity>

    @Query("SELECT * FROM sales_report_history WHERE id = :reportId LIMIT 1")
    suspend fun getReport(reportId: String): SalesReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: SalesReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRows(rows: List<SalesReportRowEntity>)

    @Transaction
    suspend fun saveReport(report: SalesReportEntity, rows: List<SalesReportRowEntity>) {
        insertReport(report)
        insertRows(rows)
    }
}
