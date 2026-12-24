package com.example.book.data

import android.content.Context
import androidx.room.withTransaction
import com.example.book.data.local.AddressEntity
import com.example.book.data.local.AppDatabase
import com.example.book.data.local.BookEntity
import com.example.book.data.local.CartItemEntity
import com.example.book.data.local.FavoriteEntity
import com.example.book.data.local.OrderEntity
import com.example.book.data.local.OrderItemEntity
import com.example.book.data.local.SalesReportEntity
import com.example.book.data.local.SalesReportRowEntity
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

    suspend fun deleteUserAccount(context: Context, userId: String): Result<Unit> = runCatching {
        if (userId.isBlank()) throw IllegalArgumentException("Invalid user id")
        db(context).userDao().deleteUserAndRelatedData(userId)
    }

    suspend fun getBiometricUsers(context: Context): List<User> {
        return db(context).userDao().getBiometricEnabledUsers().map { it.toModel() }
    }

    /**
     * Returns the email of another account that already owns Face ID on this device, or null if free.
     */
    suspend fun getBiometricConflictEmail(
        context: Context,
        currentUserId: String,
        isAdmin: Boolean
    ): String? {
        val otherUser = db(context).userDao().getBiometricEnabledUsers()
            .firstOrNull { isAdmin || it.id != currentUserId }
        if (otherUser != null) return otherUser.email

        if (!isAdmin && com.example.book.util.SessionManager(context).isAdminBiometricEnabled()) {
            return AdminCredentials.EMAIL
        }
        return null
    }

    suspend fun getAllUsers(context: Context): List<User> {
        return db(context).userDao().getAllUsersOnce().map { it.toModel() }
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
        require(book.stockQuantity >= 0) { "Stock quantity cannot be negative." }
        val cleanBook = book.copy(
            title = book.title.trim(),
            author = book.author.trim(),
            category = book.category.trim(),
            coverUrl = book.coverUrl.trim(),
            description = book.description.trim(),
            inStock = book.stockQuantity > 0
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
        val bookDao = db(context).bookDao()
        if (bookDao.getBookById(book.id) == null) {
            bookDao.upsertBook(BookEntity.fromModel(book))
        }
        return if (favDao.isFavorite(userId, book.id)) {
            favDao.removeFavorite(userId, book.id)
            false
        } else {
            favDao.addFavorite(FavoriteEntity(userId = userId, bookId = book.id))
            true
        }
    }

    suspend fun addFavorite(context: Context, userId: String, book: Book) {
        val bookDao = db(context).bookDao()
        if (bookDao.getBookById(book.id) == null) {
            bookDao.upsertBook(BookEntity.fromModel(book))
        }
        db(context).favoriteDao().addFavorite(FavoriteEntity(userId = userId, bookId = book.id))
    }

    suspend fun removeFavorite(context: Context, userId: String, bookId: String) {
        db(context).favoriteDao().removeFavorite(userId, bookId)
    }

    fun observeCart(context: Context, userId: String): Flow<List<CartItem>> {
        return db(context).cartDao().observeCartItems(userId)
            .map { rows -> rows.map { CartItem(book = it.book.toModel(), quantity = it.quantity) } }
    }

    suspend fun addToCart(context: Context, userId: String, book: Book): Result<Unit> = runCatching {
        val database = db(context)
        val bookDao = database.bookDao()
        database.withTransaction {
            if (bookDao.getBookById(book.id) == null) {
                bookDao.upsertBook(BookEntity.fromModel(book))
            }
            val storedBook = bookDao.getBookById(book.id)
                ?: throw IllegalStateException("BOOK_NOT_FOUND")
            val cartDao = database.cartDao()
            val existing = cartDao.getCartItem(userId, book.id)
            if ((existing?.quantity ?: 0) >= storedBook.stockQuantity) {
                throw IllegalStateException("INSUFFICIENT_STOCK")
            }
            cartDao.upsertCartItem(
                CartItemEntity(
                    userId = userId,
                    bookId = book.id,
                    quantity = (existing?.quantity ?: 0) + 1
                )
            )
        }
    }

    suspend fun updateCartQuantity(
        context: Context,
        userId: String,
        bookId: String,
        quantity: Int
    ): Result<Unit> = runCatching {
        val database = db(context)
        database.withTransaction {
            if (quantity <= 0) {
                database.cartDao().removeCartItem(userId, bookId)
            } else {
                val book = database.bookDao().getBookById(bookId)
                    ?: throw IllegalStateException("BOOK_NOT_FOUND")
                if (quantity > book.stockQuantity) {
                    throw IllegalStateException("INSUFFICIENT_STOCK")
                }
                database.cartDao().upsertCartItem(
                    CartItemEntity(userId = userId, bookId = bookId, quantity = quantity)
                )
            }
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

    fun observeAdminSalesReportHistory(context: Context): Flow<List<SalesReportEntity>> =
        db(context).salesReportDao().observeReports()

    suspend fun getAdminSalesReportTargets(
        context: Context,
        grouping: SalesGrouping
    ): List<SalesReportTarget> {
        ensureCatalogSeeded(context)
        val database = db(context)
        val savedBooks = database.orderDao().getAllOrderItems()
        return when (grouping) {
            SalesGrouping.BOOK -> {
                val targets = linkedMapOf<String, String>()
                savedBooks.forEach { targets.putIfAbsent(it.bookId, it.title) }
                database.bookDao().getAllBooksOnce().forEach { targets[it.id] = it.title }
                targets.map { (key, label) -> SalesReportTarget(key, label) }
            }
            SalesGrouping.CATEGORY -> {
                val categories = linkedMapOf<String, String>()
                savedBooks.forEach {
                    AdminSalesReportBuilder.categories(it.category).forEach { category ->
                        categories.putIfAbsent("category:${category.lowercase()}", category)
                    }
                }
                database.bookDao().getAllBooksOnce().forEach { book ->
                    AdminSalesReportBuilder.categories(book.category).forEach { category ->
                        categories["category:${category.lowercase()}"] = category
                    }
                }
                categories.map { (key, label) -> SalesReportTarget(key, label) }
            }
        }
    }

    suspend fun createAdminSalesReport(
        context: Context,
        grouping: SalesGrouping,
        target: SalesReportTarget,
        startDate: Long,
        endDate: Long
    ): AdminSalesReport {
        val database = db(context)
        val (orders, orderItems) = database.withTransaction {
            database.orderDao().getAllOrdersOnce() to database.orderDao().getAllOrderItems()
        }
        return AdminSalesReportBuilder.build(
            orders = orders.map { it.toModel() },
            orderItems = orderItems,
            grouping = grouping,
            target = target,
            startDate = startDate,
            endDate = endDate,
            reportId = UUID.randomUUID().toString()
        )
    }

    suspend fun getAdminSalesReport(context: Context, reportId: String): AdminSalesReport? {
        val database = db(context)
        val entity = database.salesReportDao().getReport(reportId) ?: return null
        val rows = database.salesReportDao().getReportRows(reportId).map {
            SalesReportRow(
                key = it.rowKey,
                label = it.label,
                quantity = it.quantity,
                orderCount = it.orderCount,
                sales = it.sales
            )
        }
        return AdminSalesReport(
            id = entity.id,
            grouping = SalesGrouping.fromKey(entity.grouping),
            targetKey = entity.targetKey,
            targetLabel = entity.targetLabel,
            startDate = entity.startDate,
            endDate = entity.endDate,
            createdAt = entity.createdAt,
            rows = rows,
            totalSales = entity.totalSales,
            totalUnits = entity.totalUnits,
            orderCount = entity.orderCount
        )
    }

    suspend fun saveAdminSalesReport(context: Context, report: AdminSalesReport) {
        val reportDao = db(context).salesReportDao()
        reportDao.saveReport(
            report = SalesReportEntity(
                id = report.id,
                grouping = report.grouping.key,
                targetKey = report.targetKey,
                targetLabel = report.targetLabel,
                startDate = report.startDate,
                endDate = report.endDate,
                createdAt = report.createdAt,
                totalSales = report.totalSales,
                totalUnits = report.totalUnits,
                orderCount = report.orderCount
            ),
            rows = report.rows.map {
                SalesReportRowEntity(
                    reportId = report.id,
                    rowKey = it.key,
                    label = it.label,
                    quantity = it.quantity,
                    orderCount = it.orderCount,
                    sales = it.sales
                )
            }
        )
    }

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
            dao.insertOrderItems(BookCatalogSource.createSampleOrderItems(userId))
        } else {
            // Backfill item details for existing sample orders created before order_items existed
            val sampleItems = BookCatalogSource.createSampleOrderItems(userId).groupBy { it.orderId }
            sampleItems.forEach { (orderId, items) ->
                if (dao.getOrderById(orderId) != null && dao.getOrderItems(orderId).isEmpty()) {
                    dao.insertOrderItems(items)
                }
            }
        }
    }

    suspend fun getOrderById(context: Context, orderId: String): Order? = withContext(Dispatchers.IO) {
        val database = db(context)
        val dao = database.orderDao()
        val bookDao = database.bookDao()
        val order = dao.getOrderById(orderId) ?: return@withContext null
        var items = dao.getOrderItems(orderId).map { entity ->
            val cartItem = entity.toCartItem()
            val cover = bookDao.getBookById(entity.bookId)?.coverUrl.orEmpty()
            if (cover.isNotBlank()) cartItem.copy(book = cartItem.book.copy(coverUrl = cover)) else cartItem
        }
        if (items.isEmpty()) {
            // Fallback for older orders created prior to order_items table
            val fallbackBook = BookCatalogSource.INITIAL_BOOKS.first()
            val estimatedSubtotal = (order.totalAmount - order.deliveryFee).coerceAtLeast(fallbackBook.price)
            items = listOf(
                CartItem(
                    book = fallbackBook.copy(
                        title = "${fallbackBook.title} (${order.orderNumber})",
                        price = estimatedSubtotal
                    ),
                    quantity = 1
                )
            )
        }
        order.toModel().copy(items = items)
    }

    suspend fun cancelOrder(
        context: Context,
        userId: String,
        orderId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val database = db(context)
        runCatching {
            database.withTransaction {
                val dao = database.orderDao()
                val entity = dao.getOrderById(orderId)
                    ?: throw IllegalStateException("ORDER_NOT_FOUND")
                if (entity.userId != userId) throw IllegalStateException("UNAUTHORIZED")
                val status = runCatching { OrderStatus.valueOf(entity.status) }
                    .getOrDefault(OrderStatus.PENDING)
                if (status == OrderStatus.DELIVERED || status == OrderStatus.CANCELLED) {
                    throw IllegalStateException("CANNOT_CANCEL")
                }
                val orderItems = dao.getOrderItems(orderId)
                dao.updateOrder(entity.copy(status = OrderStatus.CANCELLED.name))
                orderItems.forEach { item ->
                    database.bookDao().restoreStock(item.bookId, item.quantity)
                }
            }
        }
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
        items: List<CartItem>,
        deliveryFee: Double = 7.0
    ): Result<Order> = runCatching {
        require(items.isNotEmpty()) { "CART_EMPTY" }
        require(items.all { it.book.id.isNotBlank() && it.quantity > 0 }) { "INVALID_CART_ITEM" }
        val groupedItems = items.groupBy { it.book.id }.values.map { sameBookItems ->
            sameBookItems.first().copy(quantity = sameBookItems.sumOf { it.quantity })
        }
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
        val database = db(context)
        database.withTransaction {
            groupedItems.forEach { item ->
                if (database.bookDao().decrementStockIfAvailable(item.book.id, item.quantity) != 1) {
                    throw IllegalStateException("INSUFFICIENT_STOCK")
                }
            }
            database.orderDao().insertOrder(entity)
            database.orderDao().insertOrderItems(
                groupedItems.map { item ->
                    OrderItemEntity(
                        orderId = id,
                        bookId = item.book.id,
                        title = item.book.title,
                        author = item.book.author,
                        category = item.book.category,
                        unitPrice = item.book.price,
                        quantity = item.quantity
                    )
                }
            )
            database.cartDao().clearCart(userId)
        }
        entity.toModel()
    }
}
