package com.example.book.data

import com.example.book.data.local.BookEntity
import com.example.book.model.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookInventoryTest {

    @Test
    fun seededCatalogGetsRandomStockWithinTheConfiguredRange() {
        assertTrue(BookCatalogSource.INITIAL_BOOKS.all {
            it.stockQuantity in 1..50 && it.inStock
        })
    }

    @Test
    fun availabilityIsDerivedFromTheSavedQuantity() {
        val entity = BookEntity.fromModel(Book(id = "book-1", stockQuantity = 4, inStock = false))

        assertEquals(4, entity.stockQuantity)
        assertTrue(entity.inStock)
        assertTrue(entity.toModel().inStock)
    }

    @Test
    fun negativeModelStockIsClampedToZero() {
        val entity = BookEntity.fromModel(Book(id = "book-2", stockQuantity = -3, inStock = true))

        assertEquals(0, entity.stockQuantity)
        assertFalse(entity.inStock)
    }
}
