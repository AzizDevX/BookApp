package com.example.book.data

import android.content.Context
import com.example.book.data.local.AddressEntity
import com.example.book.data.local.AppDatabase
import com.example.book.data.local.BookEntity
import com.example.book.data.local.CartItemEntity
import com.example.book.data.local.FavoriteEntity
import com.example.book.data.local.UserEntity
import com.example.book.model.Address
import com.example.book.model.Book
import com.example.book.model.Order
import com.example.book.model.User
import com.example.book.util.CloudinaryHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
        return db(context).userDao().emailExists(email.trim())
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
        if (dao.emailExists(cleanEmail)) {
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

    // ==================== Favorites & Cart ====================

    fun observeFavorites(context: Context, userId: String): Flow<List<Book>> {
        return db(context).favoriteDao().observeFavoriteBooks(userId)
            .map { list -> list.map { it.toModel() } }
    }

    suspend fun addFavorite(context: Context, userId: String, book: Book) {
        db(context).bookDao().upsertBook(BookEntity.fromModel(book))
        db(context).favoriteDao().addFavorite(FavoriteEntity(userId = userId, bookId = book.id))
    }

    suspend fun removeFavorite(context: Context, userId: String, bookId: String) {
        db(context).favoriteDao().removeFavorite(userId, bookId)
    }

    suspend fun addToCart(context: Context, userId: String, book: Book) {
        db(context).bookDao().upsertBook(BookEntity.fromModel(book))
        db(context).cartDao().upsertCartItem(CartItemEntity(userId = userId, bookId = book.id, quantity = 1))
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
}
