package com.example.book.data

import com.example.book.model.Book
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import com.example.book.model.User
import com.example.book.util.CloudinaryHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * Shared Firebase Auth & Cloud Firestore repository.
 * Syncs Users, Books, and Orders in real-time with the Admin Dashboard.
 */
object FirebaseRepository {

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    private const val COL_USERS = "users"
    private const val COL_BOOKS = "books"
    private const val COL_ORDERS = "orders"

    fun currentUserId(): String? = auth.currentUser?.uid

    suspend fun loginWithEmail(email: String, password: String): Result<User> = try {
        val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
        val uid = result.user?.uid ?: error("Missing user ID")
        val profile = getUserProfile(uid).getOrNull() ?: User(
            id = uid,
            fullName = result.user?.displayName ?: email.substringBefore("@"),
            email = result.user?.email ?: email.trim(),
            isBiometricEnabled = true
        )
        Result.success(profile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun registerWithEmail(
        fullName: String,
        email: String,
        phone: String,
        password: String
    ): Result<User> = try {
        val cleanEmail = email.trim()
        val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
        val uid = result.user?.uid ?: error("Missing user ID")
        val user = User(
            id = uid,
            fullName = fullName.trim(),
            email = cleanEmail,
            phone = phone.trim(),
            isGoogleLinked = false,
            isBiometricEnabled = true
        )
        saveUserProfile(user).getOrThrow()
        Result.success(user)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun loginWithGoogleIdToken(idToken: String): Result<User> = try {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = auth.signInWithCredential(credential).await()
        val firebaseUser = result.user ?: error("Google sign-in failed")
        val existing = getUserProfile(firebaseUser.uid).getOrNull()
        val user = existing ?: User(
            id = firebaseUser.uid,
            fullName = firebaseUser.displayName ?: "Google User",
            email = firebaseUser.email ?: "",
            phone = firebaseUser.phoneNumber ?: "",
            profileImageUrl = firebaseUser.photoUrl?.toString() ?: "",
            isGoogleLinked = true,
            isBiometricEnabled = true
        )
        if (existing == null) {
            saveUserProfile(user)
        }
        Result.success(user)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = try {
        auth.sendPasswordResetEmail(email.trim()).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveUserProfile(user: User): Result<Unit> = try {
        val data = hashMapOf(
            "id" to user.id,
            "fullName" to user.fullName,
            "email" to user.email,
            "phone" to user.phone,
            "profileImageUrl" to user.profileImageUrl,
            "profileImagePublicId" to user.profileImagePublicId,
            "profileImageDeleteToken" to user.profileImageDeleteToken,
            "gender" to user.gender,
            "dateOfBirth" to user.dateOfBirth,
            "isGoogleLinked" to user.isGoogleLinked,
            "isBiometricEnabled" to user.isBiometricEnabled,
            "role" to "USER",
            "updatedAt" to System.currentTimeMillis()
        )
        db.collection(COL_USERS).document(user.id).set(data, SetOptions.merge()).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Deletes the user's previous Cloudinary photo via delete_token (if recent) and
     * records older public_ids in Firestore's `deleted_media` queue for backend cleanup.
     */
    suspend fun deleteOldAvatar(oldPublicId: String, oldDeleteToken: String) {
        if (oldDeleteToken.isNotBlank()) {
            val deleted = CloudinaryHelper.deleteByToken(oldDeleteToken).isSuccess
            if (deleted) return
        }
        if (oldPublicId.isNotBlank()) {
            runCatching {
                db.collection("deleted_media").add(
                    mapOf(
                        "publicId" to oldPublicId,
                        "deletedAt" to System.currentTimeMillis()
                    )
                ).await()
            }
        }
    }

    suspend fun getUserProfile(uid: String): Result<User?> = try {
        val doc = db.collection(COL_USERS).document(uid).get().await()
        if (!doc.exists()) {
            Result.success(null)
        } else {
            val user = User(
                id = doc.getString("id") ?: uid,
                fullName = doc.getString("fullName") ?: "",
                email = doc.getString("email") ?: "",
                phone = doc.getString("phone") ?: "",
                profileImageUrl = doc.getString("profileImageUrl") ?: "",
                profileImagePublicId = doc.getString("profileImagePublicId") ?: "",
                profileImageDeleteToken = doc.getString("profileImageDeleteToken") ?: "",
                gender = doc.getString("gender") ?: "",
                dateOfBirth = doc.getString("dateOfBirth") ?: "",
                isGoogleLinked = doc.getBoolean("isGoogleLinked") ?: false,
                isBiometricEnabled = doc.getBoolean("isBiometricEnabled") ?: true
            )
            Result.success(user)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun listenToBooks(onUpdate: (List<Book>) -> Unit): ListenerRegistration {
        return db.collection(COL_BOOKS)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot == null) return@addSnapshotListener
                val books = snapshot.documents.map { doc ->
                    Book(
                        id = doc.id,
                        title = doc.getString("title") ?: "",
                        author = doc.getString("author") ?: "",
                        price = doc.getDouble("price") ?: 0.0,
                        coverUrl = doc.getString("coverUrl") ?: "",
                        description = doc.getString("description") ?: "",
                        category = doc.getString("category") ?: "",
                        pages = (doc.getLong("pages") ?: 0L).toInt(),
                        language = doc.getString("language") ?: "FR",
                        rating = (doc.getDouble("rating") ?: 4.5).toFloat(),
                        inStock = doc.getBoolean("inStock") ?: true
                    )
                }
                onUpdate(books)
            }
    }

    suspend fun placeOrder(userId: String, order: Order): Result<String> = try {
        val docRef = db.collection(COL_ORDERS).document()
        val data = hashMapOf(
            "id" to docRef.id,
            "orderNumber" to order.orderNumber,
            "userId" to userId,
            "recipientName" to order.recipientName,
            "recipientPhone" to order.recipientPhone,
            "deliveryAddress" to order.deliveryAddress,
            "paymentMethod" to order.paymentMethod,
            "status" to order.status.name,
            "deliveryFee" to order.deliveryFee,
            "totalAmount" to order.totalAmount,
            "createdAt" to order.createdAt,
            "items" to order.items.map { item ->
                mapOf(
                    "bookId" to item.book.id,
                    "title" to item.book.title,
                    "author" to item.book.author,
                    "price" to item.book.price,
                    "quantity" to item.quantity,
                    "coverUrl" to item.book.coverUrl
                )
            }
        )
        docRef.set(data).await()
        Result.success(docRef.id)
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun listenToUserOrders(userId: String, onUpdate: (List<Order>) -> Unit): ListenerRegistration {
        return db.collection(COL_ORDERS)
            .whereEqualTo("userId", userId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot == null) return@addSnapshotListener
                val orders = snapshot.documents.map { doc ->
                    val statusStr = doc.getString("status") ?: OrderStatus.PENDING.name
                    val status = runCatching { OrderStatus.valueOf(statusStr) }
                        .getOrDefault(OrderStatus.PENDING)
                    Order(
                        id = doc.id,
                        orderNumber = doc.getString("orderNumber") ?: "#BK-${doc.id.take(6)}",
                        totalAmount = doc.getDouble("totalAmount") ?: 0.0,
                        deliveryFee = doc.getDouble("deliveryFee") ?: 400.0,
                        status = status,
                        deliveryAddress = doc.getString("deliveryAddress") ?: "",
                        recipientName = doc.getString("recipientName") ?: "",
                        recipientPhone = doc.getString("recipientPhone") ?: "",
                        paymentMethod = doc.getString("paymentMethod") ?: "CASH_ON_DELIVERY",
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                    )
                }
                onUpdate(orders)
            }
    }

    fun logout() {
        auth.signOut()
    }
}
