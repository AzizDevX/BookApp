package com.example.book.data

import com.example.book.data.local.OrderEntity
import com.example.book.data.local.OrderItemEntity
import com.example.book.model.Book
import com.example.book.model.OrderStatus
import kotlin.random.Random

/**
 * Static fallback catalog & sample orders used until the Admin Dashboard backend API is connected.
 * All prices are in Tunisian Dinars (TND).
 * When the Admin Dashboard API is ready, replace/sync via BookAppRepository.syncCatalogFromAdmin(books).
 */
object BookCatalogSource {

    val INITIAL_BOOKS: List<Book> = listOf(
        Book(
            id = "bk_001",
            title = "Clean Code",
            author = "Robert C. Martin",
            price = 68.50,
            coverUrl = "https://covers.openlibrary.org/b/isbn/9780132350884-L.jpg",
            description = "A handbook of agile software craftsmanship. Even bad code can function, but if code isn't clean, it can bring a development organization to its knees.",
            category = "Science, Tech",
            pages = 464,
            language = "EN",
            rating = 4.9f,
            stockQuantity = 0
        ),
        Book(
            id = "bk_002",
            title = "The Alchemist",
            author = "Paulo Coelho",
            price = 32.00,
            coverUrl = "https://covers.openlibrary.org/b/isbn/9780062315007-L.jpg",
            description = "An unforgettable story about the essential wisdom of listening to your heart, recognizing opportunity, and following your dreams across the desert.",
            category = "Fiction, History",
            pages = 208,
            language = "EN",
            rating = 4.8f,
            stockQuantity = 0
        ),
        Book(
            id = "bk_003",
            title = "Sapiens: A Brief History",
            author = "Yuval Noah Harari",
            price = 54.00,
            coverUrl = "https://covers.openlibrary.org/b/isbn/9780062316097-L.jpg",
            description = "From a renowned historian comes a groundbreaking narrative of humanity's creation and evolution that explores how biology and history shaped modern society.",
            category = "History",
            pages = 443,
            language = "EN",
            rating = 4.8f,
            stockQuantity = 0
        ),
        Book(
            id = "bk_004",
            title = "Le Petit Prince",
            author = "Antoine de Saint-Exupéry",
            price = 24.50,
            coverUrl = "https://covers.openlibrary.org/b/isbn/9780156012195-L.jpg",
            description = "A poetic tale of a young prince who visits various planets in space, including Earth, and explores themes of loneliness, friendship, love, and loss.",
            category = "Kids, Fiction",
            pages = 96,
            language = "FR",
            rating = 4.9f,
            stockQuantity = 0
        ),
        Book(
            id = "bk_005",
            title = "Atomic Habits",
            author = "James Clear",
            price = 45.00,
            coverUrl = "https://covers.openlibrary.org/b/isbn/9780735211292-L.jpg",
            description = "An easy and proven way to build good habits and break bad ones. Tiny changes, remarkable results.",
            category = "Science, Tech",
            pages = 320,
            language = "EN",
            rating = 4.9f,
            stockQuantity = 0
        ),
        Book(
            id = "bk_006",
            title = "Histoire de la Tunisie",
            author = "Hédi Slim",
            price = 49.00,
            coverUrl = "https://covers.openlibrary.org/b/isbn/9782213621968-L.jpg",
            description = "Une fresque complète de l'histoire tunisienne, de Carthage antique à l'époque contemporaine.",
            category = "History",
            pages = 380,
            language = "FR",
            rating = 4.7f,
            stockQuantity = 0
        ),
        Book(
            id = "bk_007",
            title = "The Story of Art",
            author = "E.H. Gombrich",
            price = 75.00,
            coverUrl = "https://covers.openlibrary.org/b/isbn/9780714832470-L.jpg",
            description = "One of the most famous and popular books on art ever written, covering painting, sculpture, and architecture from prehistoric times to the modern era.",
            category = "Art, History",
            pages = 688,
            language = "EN",
            rating = 4.8f,
            stockQuantity = 0
        ),
        Book(
            id = "bk_008",
            title = "L'Étranger",
            author = "Albert Camus",
            price = 26.00,
            coverUrl = "https://covers.openlibrary.org/b/isbn/9782070360024-L.jpg",
            description = "Chef-d'œuvre de la littérature française du XXe siècle explorant l'absurde et la condition humaine.",
            category = "Fiction, History",
            pages = 159,
            language = "FR",
            rating = 4.7f,
            stockQuantity = 0
        )
    ).map { book ->
        val stock = Random.nextInt(from = 1, until = 51)
        book.copy(stockQuantity = stock, inStock = true)
    }

    fun createSampleOrders(userId: String, recipientName: String, recipientPhone: String): List<OrderEntity> {
        val now = System.currentTimeMillis()
        val safeName = recipientName.ifBlank { "Aziz Customer" }
        val safePhone = recipientPhone.ifBlank { "+21655123456" }
        return listOf(
            OrderEntity(
                id = "ord_${userId}_1",
                orderNumber = "#BK-2026-001",
                userId = userId,
                totalAmount = 75.50,
                deliveryFee = 7.0,
                status = OrderStatus.SHIPPED.name,
                deliveryAddress = "Avenue Habib Bourguiba, Tunis, Tunisia",
                recipientName = safeName,
                recipientPhone = safePhone,
                paymentMethod = "CASH_ON_DELIVERY",
                createdAt = now - 86_400_000L
            ),
            OrderEntity(
                id = "ord_${userId}_2",
                orderNumber = "#BK-2026-002",
                userId = userId,
                totalAmount = 63.50,
                deliveryFee = 7.0,
                status = OrderStatus.DELIVERED.name,
                deliveryAddress = "Rue de la Plage, Sousse, Tunisia",
                recipientName = safeName,
                recipientPhone = safePhone,
                paymentMethod = "CASH_ON_DELIVERY",
                createdAt = now - 432_000_000L
            )
        )
    }

    fun createSampleOrderItems(userId: String): List<OrderItemEntity> {
        val cleanCode = INITIAL_BOOKS[0]
        val alchemist = INITIAL_BOOKS[1]
        val petitPrince = INITIAL_BOOKS[3]
        return listOf(
            OrderItemEntity(
                orderId = "ord_${userId}_1",
                bookId = cleanCode.id,
                title = cleanCode.title,
                author = cleanCode.author,
                category = cleanCode.category,
                unitPrice = cleanCode.price,
                quantity = 1
            ),
            OrderItemEntity(
                orderId = "ord_${userId}_2",
                bookId = alchemist.id,
                title = alchemist.title,
                author = alchemist.author,
                category = alchemist.category,
                unitPrice = alchemist.price,
                quantity = 1
            ),
            OrderItemEntity(
                orderId = "ord_${userId}_2",
                bookId = petitPrince.id,
                title = petitPrince.title,
                author = petitPrince.author,
                category = petitPrince.category,
                unitPrice = petitPrince.price,
                quantity = 1
            )
        )
    }
}
