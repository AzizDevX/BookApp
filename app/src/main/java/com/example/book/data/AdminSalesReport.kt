package com.example.book.data

import com.example.book.data.local.OrderItemEntity
import com.example.book.model.Order
import com.example.book.model.OrderStatus

enum class SalesGrouping(val key: String) {
    BOOK("book"),
    CATEGORY("category");

    companion object {
        fun fromKey(key: String): SalesGrouping =
            values().firstOrNull { it.key == key } ?: BOOK
    }
}

data class SalesReportTarget(
    val key: String,
    val label: String
)

data class SalesReportRow(
    val key: String,
    val label: String,
    val quantity: Int,
    val orderCount: Int,
    val sales: Double
)

data class AdminSalesReport(
    val id: String,
    val grouping: SalesGrouping,
    val targetKey: String,
    val targetLabel: String,
    val startDate: Long,
    val endDate: Long,
    val createdAt: Long,
    val rows: List<SalesReportRow>,
    val totalSales: Double,
    val totalUnits: Int,
    val orderCount: Int
)

object AdminSalesReportBuilder {
    const val LEGACY_KEY = "__unattributed_legacy_orders__"
    const val LEGACY_LABEL = "Unattributed legacy orders"

    fun build(
        orders: List<Order>,
        orderItems: List<OrderItemEntity>,
        grouping: SalesGrouping,
        target: SalesReportTarget,
        startDate: Long,
        endDate: Long,
        now: Long = System.currentTimeMillis(),
        reportId: String
    ): AdminSalesReport {
        require(startDate <= endDate) { "Start date must be on or before end date." }
        val itemsByOrder = orderItems.groupBy { it.orderId }
        val aggregates = linkedMapOf<String, Aggregate>()
        val includedOrders = orders.filter {
            it.status != OrderStatus.CANCELLED && it.createdAt in startDate..endDate
        }

        includedOrders.forEach orderLoop@{ order ->
            val items = itemsByOrder[order.id].orEmpty()
            if (items.isEmpty()) {
                val aggregate = aggregates.getOrPut(LEGACY_KEY) { Aggregate(LEGACY_LABEL) }
                aggregate.sales += (order.totalAmount - order.deliveryFee).coerceAtLeast(0.0)
                aggregate.orderIds += order.id
                return@orderLoop
            }

            items.filter { item ->
                when (grouping) {
                    SalesGrouping.BOOK -> item.bookId == target.key
                    SalesGrouping.CATEGORY -> categories(item.category).any {
                        "category:${it.lowercase()}" == target.key
                    }
                }
            }.forEach { item ->
                val aggregate = aggregates.getOrPut(target.key) { Aggregate(target.label) }
                aggregate.quantity += item.quantity
                aggregate.sales += item.unitPrice * item.quantity
                aggregate.orderIds += order.id
            }
        }

        if (target.key !in aggregates) {
            aggregates[target.key] = Aggregate(target.label)
        }
        val rows = aggregates.map { (key, aggregate) ->
            SalesReportRow(
                key = key,
                label = aggregate.label,
                quantity = aggregate.quantity,
                orderCount = aggregate.orderIds.size,
                sales = aggregate.sales
            )
        }.sortedByDescending { it.sales }

        return AdminSalesReport(
            id = reportId,
            grouping = grouping,
            targetKey = target.key,
            targetLabel = target.label,
            startDate = startDate,
            endDate = endDate,
            createdAt = now,
            rows = rows,
            totalSales = rows.filterNot { it.key == LEGACY_KEY }.sumOf { it.sales },
            totalUnits = rows.filterNot { it.key == LEGACY_KEY }.sumOf { it.quantity },
            orderCount = rows.filterNot { it.key == LEGACY_KEY }.sumOf { it.orderCount }
        )
    }

    fun categories(value: String): List<String> =
        value.split(",").map { it.trim() }.filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .ifEmpty { listOf("Uncategorized") }

    private class Aggregate(val label: String) {
        var quantity: Int = 0
        var sales: Double = 0.0
        val orderIds = mutableSetOf<String>()
    }
}
