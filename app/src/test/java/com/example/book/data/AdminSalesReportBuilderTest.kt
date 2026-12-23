package com.example.book.data

import com.example.book.data.local.OrderItemEntity
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class AdminSalesReportBuilderTest {

    @Test
    fun bookReportIncludesOnlySelectedBookAndKeepsLegacySalesSeparate() {
        val report = AdminSalesReportBuilder.build(
            orders = listOf(
                order(id = "book-order", total = 54.0),
                order(id = "legacy-order", total = 57.0),
                order(id = "cancelled-order", total = 27.0, status = OrderStatus.CANCELLED)
            ),
            orderItems = listOf(
                line(orderId = "book-order", bookId = "book-a", category = "Fiction, History", price = 20.0, quantity = 2),
                line(orderId = "book-order", bookId = "book-b", category = "Science", price = 7.0, quantity = 1)
            ),
            grouping = SalesGrouping.BOOK,
            target = SalesReportTarget("book-a", "Book A"),
            startDate = 0L,
            endDate = 100L,
            now = 90L,
            reportId = "report-1"
        )

        assertEquals(40.0, report.totalSales, 0.0)
        assertEquals(2, report.totalUnits)
        assertEquals(1, report.orderCount)
        assertEquals(2, report.rows.size)
        assertEquals(50.0, report.rows.first { it.key == AdminSalesReportBuilder.LEGACY_KEY }.sales, 0.0)
    }

    @Test
    fun categoryReportIncludesBooksTaggedWithSelectedCategory() {
        val report = AdminSalesReportBuilder.build(
            orders = listOf(order(id = "order-1", total = 54.0)),
            orderItems = listOf(
                line(orderId = "order-1", bookId = "book-a", category = "Fiction, History", price = 20.0, quantity = 2),
                line(orderId = "order-1", bookId = "book-b", category = "History", price = 7.0, quantity = 1)
            ),
            grouping = SalesGrouping.CATEGORY,
            target = SalesReportTarget("category:history", "History"),
            startDate = 0L,
            endDate = 100L,
            reportId = "report-2"
        )

        assertEquals(47.0, report.totalSales, 0.0)
        assertEquals(3, report.totalUnits)
        assertEquals(1, report.orderCount)
        assertEquals("History", report.rows.first { it.key == "category:history" }.label)
    }

    private fun order(
        id: String,
        total: Double,
        status: OrderStatus = OrderStatus.PENDING
    ) = Order(
        id = id,
        totalAmount = total,
        deliveryFee = 7.0,
        status = status,
        createdAt = 50L
    )

    private fun line(
        orderId: String,
        bookId: String,
        category: String,
        price: Double,
        quantity: Int
    ) = OrderItemEntity(
        orderId = orderId,
        bookId = bookId,
        title = "Book $bookId",
        author = "Author",
        category = category,
        unitPrice = price,
        quantity = quantity
    )
}
