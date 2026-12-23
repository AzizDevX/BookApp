package com.example.book.data

import android.content.Context
import com.example.book.data.local.AddressEntity
import com.example.book.data.local.AppDatabase
import com.example.book.data.local.BookEntity
import com.example.book.data.local.CartItemEntity
import com.example.book.data.local.FavoriteEntity
import com.example.book.data.local.OrderEntity
import com.example.book.data.local.UserEntity
import com.example.book.model.Address
import com.example.book.model.Book
import com.example.book.model.CartItem
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import com.example.book.model.User
import com.example.book.util.AdminCredentials
import com.example.book.util.CloudinaryHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

/**
 * Local Room Database repository for Users, Tunisia Addresses, Favorites, Cart, Books & Orders.
 */
object BookAppRepository {

    private fun db(context: Context) = AppDatabase.getInstance(context)

    private fun hashPassword(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(password.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    // ==================== Authentication & Users ====================

    suspend fun emailExists(context: Context, email: String): Boolean {
        return AdminCredentials.isAdminEmail(email) || db(context).userDao().emailExists(email.trim())
    }

    suspend fun loginWithEmail(context: Context, email: String, password: String): Result<User> {
        val entity = db(context).userDao().getUserByEmail(email.trim())
            ?: return Result.failure(IllegalArgumentException("INVALID_CREDENTIALS"))

        if (entity.passwordHash != hashPassword(password)) {
            return Result.failure(IllegalArgumentException("INVALID_CREDENTIALS"))
        }
        return Result.success(entity.toModel())
    }

    /**
     * Called ONLY after the user completes email code verification during registration.
     */
    suspend fun registerVerifiedUser(
        context: Context,
        fullName: String,
        email: String,
        phone: String,
        password: String
    ): Result<User> {
        val cleanEmail = email.trim().lowercase()
        val dao = db(context).userDao()
        if (AdminCredentials.isAdminEmail(cleanEmail) || dao.emailExists(cleanEmail)) {
            return Result.failure(IllegalStateException("EMAIL_EXISTS"))
        }
        val uid = "usr_${UUID.randomUUID()}"
        val entity = UserEntity(
            id = uid,
            fullName = fullName.trim(),
            email = cleanEmail,
            passwordHash = hashPassword(password),
            phone = phone.trim(),
            isGoogleLinked = false,
            isBiometricEnabled = false
        )
        dao.upsertUser(entity)
        return Result.success(entity.toModel())
    }

    suspend fun loginWithGoogle(
        context: Context,
        googleId: String,
        fullName: String,
        email: String,
        photoUrl: String
    ): Result<User> {
        val cleanEmail = email.trim().lowercase()
        if (AdminCredentials.isAdminEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("ADMIN_EMAIL_RESERVED"))
        }
        val dao = db(context).userDao()
        val existing = dao.getUserByEmail(cleanEmail)
        val entity = existing?.copy(
            fullName = existing.fullName.ifBlank { fullName },
            profileImageUrl = existing.profileImageUrl.ifBlank { photoUrl },
            isGoogleLinked = true
        ) ?: UserEntity(
            id = googleId.ifBlank { "google_${UUID.randomUUID()}" },
            fullName = fullName.ifBlank { "Google User" },
            email = cleanEmail,
            profileImageUrl = photoUrl,
            isGoogleLinked = true,
            isBiometricEnabled = false
        )
        dao.upsertUser(entity)
        return Result.success(entity.toModel())
    }

    suspend fun getUserProfile(context: Context, uid: String): User? {
        return db(context).userDao().getUserById(uid)?.toModel()
    }

    fun observeAdminUsers(context: Context): Flow<List<User>> =
        db(context).userDao().observeAllUsers().map { users -> users.map { it.toModel() } }

    suspend fun deleteAdminUser(context: Context, userId: String): Result<Unit> = runCatching {
        db(context).userDao().deleteUserAndRelatedData(userId)
    }

    suspend fun getBiometricUsers(context: Context): List<User> {
        return db(context).userDao().getBiometricEnabledUsers().map { it.toModel() }
    }

    suspend fun saveUserProfile(context: Context, user: User): Result<Unit> = runCatching {
        val dao = db(context).userDao()
        val existing = dao.getUserById(user.id)
        val updated = (existing ?: UserEntity(id = user.id, fullName = user.fullName, email = user.email)).copy(
            fullName = user.fullName,
            email = user.email.trim().lowercase(),
            phone = user.phone,
            profileImageUrl = user.profileImageUrl,
            profileImagePublicId = user.profileImagePublicId,
            profileImageDeleteToken = user.profileImageDeleteToken,
            gender = user.gender,
            dateOfBirth = user.dateOfBirth,
            isGoogleLinked = user.isGoogleLinked,
            isBiometricEnabled = user.isBiometricEnabled
        )
        dao.upsertUser(updated)
    }

    suspend fun deleteOldAvatar(oldDeleteToken: String) {
        if (oldDeleteToken.isNotBlank()) {
            CloudinaryHelper.deleteByToken(oldDeleteToken)
        }
    }

    suspend fun hasLocalPassword(context: Context, userId: String): Boolean {
        val entity = db(context).userDao().getUserById(userId) ?: return false
        return entity.passwordHash.isNotBlank()
    }

    suspend fun verifyPasswordAndSetBiometric(
        context: Context,
        userId: String,
        password: String?,
        enable: Boolean
    ): Result<User> {
        val dao = db(context).userDao()
        val entity = dao.getUserById(userId)
            ?: return Result.failure(IllegalStateException("User not found"))

        if (enable && entity.passwordHash.isNotBlank()) {
            if (password.isNullOrEmpty() || entity.passwordHash != hashPassword(password)) {
                return Result.failure(IllegalArgumentException("WRONG_PASSWORD"))
            }
        }

        val updated = entity.copy(isBiometricEnabled = enable)
        dao.upsertUser(updated)
        return Result.success(updated.toModel())
    }

    suspend fun resetPassword(
        context: Context,
        email: String,
        newPassword: String
    ): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        val dao = db(context).userDao()
        val entity = dao.getUserByEmail(cleanEmail)
            ?: return Result.failure(IllegalStateException("User not found"))
        dao.upsertUser(entity.copy(passwordHash = hashPassword(newPassword)))
        return Result.success(Unit)
    }

    // ==================== Books Catalog (Static Seed -> Admin API Ready) ====================

    suspend fun ensureCatalogSeeded(context: Context) = withContext(Dispatchers.IO) {
        val dao = db(context).bookDao()
        if (dao.countBooks() == 0) {
            dao.upsertBooks(BookCatalogSource.INITIAL_BOOKS.map { BookEntity.fromModel(it) })
        }
    }

    /**
     * Call this when the Admin Dashboard API returns live books to replace/update the Room cache.
     */
    suspend fun syncCatalogFromAdmin(context: Context, books: List<Book>) {
        if (books.isNotEmpty()) {
            db(context).bookDao().upsertBooks(books.map { BookEntity.fromModel(it) })
        }
    }

    fun observeBooks(context: Context): Flow<List<Book>> {
        return db(context).bookDao().observeAllBooks()
            .map { list -> list.map { it.toModel() } }
    }

    suspend fun getBookById(context: Context, bookId: String): Book? {
        return db(context).bookDao().getBookById(bookId)?.toModel()
    }

    suspend fun saveAdminBook(context: Context, book: Book): Result<Unit> = runCatching {
        val cleanBook = book.copy(
            title = book.title.trim(),
            author = book.author.trim(),
            category = book.category.trim(),
            coverUrl = book.coverUrl.trim(),
            description = book.description.trim()
        )
        db(context).bookDao().upsertBook(BookEntity.fromModel(cleanBook))
    }

    suspend fun deleteAdminBook(context: Context, bookId: String): Result<Unit> = runCatching {
        db(context).bookDao().deleteBookAndReferences(bookId)
    }

    // ==================== Favorites & Cart ====================

    fun observeFavorites(context: Context, userId: String): Flow<List<Book>> {
        return db(context).favoriteDao().observeFavoriteBooks(userId)
            .map { list -> list.map { it.toModel() } }
    }

    suspend fun isFavorite(context: Context, userId: String, bookId: String): Boolean {
        return db(context).favoriteDao().isFavorite(userId, bookId)
    }

    suspend fun toggleFavorite(context: Context, userId: String, book: Book): Boolean {
        val favDao = db(context).favoriteDao()
        return if (favDao.isFavorite(userId, book.id)) {
            favDao.removeFavorite(userId, book.id)
            false
        } else {
            db(context).bookDao().upsertBook(BookEntity.fromModel(book))
            favDao.addFavorite(FavoriteEntity(userId = userId, bookId = book.id))
            true
        }
    }

    suspend fun addFavorite(context: Context, userId: String, book: Book) {
        db(context).bookDao().upsertBook(BookEntity.fromModel(book))
        db(context).favoriteDao().addFavorite(FavoriteEntity(userId = userId, bookId = book.id))
    }

    suspend fun removeFavorite(context: Context, userId: String, bookId: String) {
        db(context).favoriteDao().removeFavorite(userId, bookId)
    }

    fun observeCart(context: Context, userId: String): Flow<List<CartItem>> {
        return db(context).cartDao().observeCartItems(userId)
            .map { rows -> rows.map { CartItem(book = it.book.toModel(), quantity = it.quantity) } }
    }

    suspend fun addToCart(context: Context, userId: String, book: Book) {
        db(context).bookDao().upsertBook(BookEntity.fromModel(book))
        val cartDao = db(context).cartDao()
        val existing = cartDao.getCartItem(userId, book.id)
        val newQty = (existing?.quantity ?: 0) + 1
        cartDao.upsertCartItem(CartItemEntity(userId = userId, bookId = book.id, quantity = newQty))
    }

    suspend fun updateCartQuantity(context: Context, userId: String, bookId: String, quantity: Int) {
        val cartDao = db(context).cartDao()
        if (quantity <= 0) {
            cartDao.removeCartItem(userId, bookId)
        } else {
            cartDao.upsertCartItem(CartItemEntity(userId = userId, bookId = bookId, quantity = quantity))
        }
    }

    suspend fun removeFromCart(context: Context, userId: String, bookId: String) {
        db(context).cartDao().removeCartItem(userId, bookId)
    }

    // ==================== Tunisia Shipping Addresses ====================

    fun observeAddresses(context: Context, userId: String): Flow<List<Address>> {
        return db(context).addressDao().observeAddresses(userId)
            .map { list -> list.map { it.toModel() } }
    }

    suspend fun saveAddress(context: Context, userId: String, address: Address): Result<String> = runCatching {
        val id = address.id.ifBlank { "addr_${UUID.randomUUID()}" }
        val entity = AddressEntity(
            id = id,
            userId = userId,
            label = address.label,
            fullName = address.fullName.trim(),
            phone = address.phone.trim(),
            street = address.street.trim(),
            city = address.city.trim(),
            governorate = address.governorate.trim(),
            country = "Tunisia",
            isDefault = address.isDefault,
            createdAt = if (address.createdAt > 0L) address.createdAt else System.currentTimeMillis()
        )
        db(context).addressDao().saveAddressAtomic(userId, entity)
    }

    suspend fun setDefaultAddress(context: Context, userId: String, addressId: String): Result<Unit> = runCatching {
        db(context).addressDao().setDefaultAtomic(userId, addressId)
    }

    suspend fun deleteAddress(context: Context, userId: String, addressId: String): Result<Unit> = runCatching {
        db(context).addressDao().deleteAddressAtomic(userId, addressId)
    }

    // ==================== Orders ====================

    fun observeOrders(context: Context, userId: String): Flow<List<Order>> {
        return db(context).orderDao().observeOrders(userId)
            .map { list -> list.map { it.toModel() } }
    }

    fun observeAllOrders(context: Context): Flow<List<Order>> =
        db(context).orderDao().observeAllOrders().map { orders -> orders.map { it.toModel() } }

    suspend fun seedSampleOrdersIfEmpty(
        context: Context,
        userId: String,
        recipientName: String,
        recipientPhone: String
    ) = withContext(Dispatchers.IO) {
        val dao = db(context).orderDao()
        if (dao.countOrdersForUser(userId) == 0) {
            BookCatalogSource.createSampleOrders(userId, recipientName, recipientPhone)
                .forEach { dao.insertOrder(it) }
        }
    }

    suspend fun getOrderById(context: Context, orderId: String): Order? = withContext(Dispatchers.IO) {
        db(context).orderDao().getOrderById(orderId)?.toModel()
    }

    suspend fun cancelOrder(
        context: Context,
        userId: String,
        orderId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val dao = db(context).orderDao()
        val entity = dao.getOrderById(orderId)
            ?: return@withContext Result.failure(IllegalStateException("ORDER_NOT_FOUND"))
        if (entity.userId != userId) {
            return@withContext Result.failure(IllegalStateException("UNAUTHORIZED"))
        }
        val status = runCatching { OrderStatus.valueOf(entity.status) }.getOrDefault(OrderStatus.PENDING)
        if (status == OrderStatus.DELIVERED || status == OrderStatus.CANCELLED) {
            return@withContext Result.failure(IllegalStateException("CANNOT_CANCEL"))
        }
        dao.insertOrder(entity.copy(status = OrderStatus.CANCELLED.name))
        Result.success(Unit)
    }

    suspend fun updateOrderStatus(
        context: Context,
        orderId: String,
        newStatus: OrderStatus
    ): Result<Order> = withContext(Dispatchers.IO) {
        val dao = db(context).orderDao()
        val entity = dao.getOrderById(orderId)
            ?: return@withContext Result.failure(IllegalStateException("ORDER_NOT_FOUND"))
        val updated = entity.copy(status = newStatus.name)
        dao.insertOrder(updated)
        Result.success(updated.toModel())
    }

    suspend fun deleteOrder(
        context: Context,
        orderId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            db(context).orderDao().deleteOrderById(orderId)
        }
    }

    suspend fun placeOrderFromCart(
        context: Context,
        userId: String,
        recipientName: String,
        recipientPhone: String,
        deliveryAddress: String,
        totalAmount: Double,
        deliveryFee: Double = 7.0
    ): Result<Order> = runCatching {
        val id = "ord_${UUID.randomUUID()}"
        val orderNumber = "#BK-${(1000..9999).random()}"
        val entity = OrderEntity(
            id = id,
            orderNumber = orderNumber,
            userId = userId,
            totalAmount = totalAmount,
            deliveryFee = deliveryFee,
            status = OrderStatus.PENDING.name,
            deliveryAddress = deliveryAddress,
            recipientName = recipientName,
            recipientPhone = recipientPhone,
            paymentMethod = "CASH_ON_DELIVERY",
            createdAt = System.currentTimeMillis()
        )
        db(context).orderDao().insertOrder(entity)
        db(context).cartDao().clearCart(userId)
        entity.toModel()
    }
}
