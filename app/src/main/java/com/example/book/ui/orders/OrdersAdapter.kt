package com.example.book.ui.orders

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.book.R
import com.example.book.databinding.ItemOrderBinding
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import com.example.book.util.CartNotificationHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OrdersAdapter(
    private val onOrderClick: (Order) -> Unit,
    private val onCancelClick: (Order) -> Unit
) : RecyclerView.Adapter<OrdersAdapter.ViewHolder>() {

    private val items = mutableListOf<Order>()
    private val dateFormatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

    fun submitList(orders: List<Order>) {
        items.clear()
        items.addAll(orders)
        notifyDataSetChanged()
    }

    inner class ViewHolder(val binding: ItemOrderBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemOrderBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val order = items[position]
        val ctx = holder.itemView.context

        holder.binding.tvOrderNumber.text = order.orderNumber.ifBlank {
            "#BK-${order.id.takeLast(6).uppercase()}"
        }

        val totalFormatted = ctx.getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(order.totalAmount)
        )
        holder.binding.tvOrderDate.text = "${dateFormatter.format(Date(order.createdAt))} • $totalFormatted"

        val (statusText, statusColorRes, statusBgColorRes) = when (order.status) {
            OrderStatus.PENDING -> Triple(
                ctx.getString(R.string.lbl_pending),
                R.color.colorStatusPending,
                R.color.colorStatusPendingBg
            )
            OrderStatus.PROCESSING -> Triple(
                ctx.getString(R.string.lbl_confirmed),
                R.color.colorStatusProcessing,
                R.color.colorStatusProcessingBg
            )
            OrderStatus.SHIPPED -> Triple(
                ctx.getString(R.string.lbl_shipped),
                R.color.colorStatusShipped,
                R.color.colorStatusShippedBg
            )
            OrderStatus.OUT_FOR_DELIVERY -> Triple(
                ctx.getString(R.string.lbl_out_for_delivery),
                R.color.colorStatusShipped,
                R.color.colorStatusShippedBg
            )
            OrderStatus.DELIVERED -> Triple(
                ctx.getString(R.string.lbl_delivered),
                R.color.colorStatusDelivered,
                R.color.colorStatusDeliveredBg
            )
            OrderStatus.CANCELLED -> Triple(
                ctx.getString(R.string.lbl_cancelled),
                R.color.colorStatusCancelled,
                R.color.colorStatusCancelledBg
            )
        }

        holder.binding.tvOrderStatus.text = statusText
        holder.binding.tvOrderStatus.setTextColor(ContextCompat.getColor(ctx, statusColorRes))
        holder.binding.tvOrderStatus.setBackgroundResource(R.drawable.bg_status_chip)
        holder.binding.tvOrderStatus.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(ctx, statusBgColorRes))

        val stepLevel = when (order.status) {
            OrderStatus.PENDING -> 1
            OrderStatus.PROCESSING -> 2
            OrderStatus.SHIPPED, OrderStatus.OUT_FOR_DELIVERY -> 3
            OrderStatus.DELIVERED -> 4
            OrderStatus.CANCELLED -> 0
        }

        val activeLineColor = ContextCompat.getColor(ctx, R.color.colorAccent)
        val inactiveLineColor = ContextCompat.getColor(ctx, R.color.colorDivider)

        holder.binding.layoutOrderStepper.visibility =
            if (order.status == OrderStatus.CANCELLED) View.GONE else View.VISIBLE

        holder.binding.dotStep1.setBackgroundResource(
            if (stepLevel >= 1) R.drawable.bg_circle_accent else R.drawable.bg_circle_primary
        )
        holder.binding.lineStep1.setBackgroundColor(if (stepLevel >= 2) activeLineColor else inactiveLineColor)
        holder.binding.dotStep2.setBackgroundResource(
            if (stepLevel >= 2) R.drawable.bg_circle_accent else R.drawable.bg_circle_primary
        )
        holder.binding.lineStep2.setBackgroundColor(if (stepLevel >= 3) activeLineColor else inactiveLineColor)
        holder.binding.dotStep3.setBackgroundResource(
            if (stepLevel >= 3) R.drawable.bg_circle_accent else R.drawable.bg_circle_primary
        )
        holder.binding.lineStep3.setBackgroundColor(if (stepLevel >= 4) activeLineColor else inactiveLineColor)
        holder.binding.dotStep4.setBackgroundResource(
            if (stepLevel >= 4) R.drawable.bg_circle_accent else R.drawable.bg_circle_primary
        )

        holder.binding.cardOrderItem.setOnClickListener { onOrderClick(order) }

        val canCancel = order.status != OrderStatus.DELIVERED && order.status != OrderStatus.CANCELLED
        holder.binding.btnCancelOrder.visibility = if (canCancel) View.VISIBLE else View.GONE
        holder.binding.btnCancelOrder.setOnClickListener { onCancelClick(order) }
    }

    override fun getItemCount(): Int = items.size
}
