package com.example.book.ui.orders

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityOrderDetailBinding
import com.example.book.databinding.ItemOrderDetailBookBinding
import com.example.book.model.CartItem
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CartNotificationHelper
import com.example.book.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OrderDetailActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityOrderDetailBinding
    private val dateFormatter = SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault())
    private val shortDateFormatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    private var orderId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOrderDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarOrderDetail)

        binding.toolbarOrderDetail.setNavigationOnClickListener { finish() }
        binding.rvOrderDetailItems.layoutManager = LinearLayoutManager(this)

        orderId = intent.getStringExtra(EXTRA_ORDER_ID).orEmpty()
        if (orderId.isBlank()) {
            finish()
            return
        }
    }

    override fun onResume() {
        super.onResume()
        if (orderId.isBlank()) return
        lifecycleScope.launch {
            val order = BookAppRepository.getOrderById(this@OrderDetailActivity, orderId)
            if (order == null) {
                finish()
                return@launch
            }
            bindOrder(order)
        }
    }

    private fun bindOrder(order: Order) {
        val number = order.orderNumber.ifBlank { "#BK-${order.id.takeLast(6).uppercase()}" }
        binding.toolbarOrderDetail.title = "${getString(R.string.lbl_order_number)} $number"

        val orderDate = dateFormatter.format(Date(order.createdAt))
        val etaDate = shortDateFormatter.format(Date(order.createdAt + 3 * 86_400_000L))

        binding.tvStepPendingDate.text = orderDate
        binding.tvStepProcessingDate.text = orderDate
        binding.tvStepShippedDate.text = orderDate
        binding.tvDeliveryName.text = order.recipientName
        binding.tvDeliveryPhone.text = order.recipientPhone
        binding.tvDeliveryAddress.text = order.deliveryAddress
        binding.tvEstimatedDeliveryDate.text = if (order.status == OrderStatus.CANCELLED) {
            getString(R.string.lbl_cancelled)
        } else {
            etaDate
        }

        // Dynamic 5-step status timeline highlight
        val doneColor = ContextCompat.getColor(this, R.color.colorStatusDelivered)
        val currentColor = ContextCompat.getColor(this, R.color.colorPrimary)
        val pendingColor = ContextCompat.getColor(this, R.color.colorDivider)
        val cancelledColor = ContextCompat.getColor(this, R.color.colorStatusCancelled)
        val primaryTextColor = ContextCompat.getColor(this, R.color.colorTextPrimary)
        val secondaryTextColor = ContextCompat.getColor(this, R.color.colorTextSecondary)

        val level = when (order.status) {
            OrderStatus.PENDING -> 1
            OrderStatus.PROCESSING -> 2
            OrderStatus.SHIPPED -> 3
            OrderStatus.DELIVERED -> 4
            OrderStatus.CANCELLED -> 0
        }

        binding.tvOrderStatusTitle.text = if (order.status == OrderStatus.CANCELLED) {
            "${getString(R.string.lbl_order_status)} — ${getString(R.string.lbl_cancelled)}"
        } else {
            getString(R.string.lbl_order_status)
        }

        fun bindTimelineStep(
            stepIndex: Int,
            icon: android.widget.ImageView,
            label: android.widget.TextView,
            dateView: android.widget.TextView,
            lineAfter: android.view.View?
        ) {
            when {
                order.status == OrderStatus.CANCELLED -> {
                    icon.setImageResource(if (stepIndex == 1) R.drawable.ic_close else R.drawable.ic_step_pending)
                    icon.setColorFilter(if (stepIndex == 1) cancelledColor else pendingColor)
                    label.setTextColor(if (stepIndex == 1) cancelledColor else secondaryTextColor)
                    dateView.text = if (stepIndex == 1) orderDate else "—"
                    dateView.setTextColor(secondaryTextColor)
                    lineAfter?.setBackgroundColor(pendingColor)
                }
                level > stepIndex || (level == 4 && stepIndex == 4) -> {
                    icon.setImageResource(R.drawable.ic_step_done)
                    icon.setColorFilter(doneColor)
                    label.setTextColor(doneColor)
                    dateView.text = orderDate
                    dateView.setTextColor(secondaryTextColor)
                    lineAfter?.setBackgroundColor(doneColor)
                }
                level == stepIndex -> {
                    icon.setImageResource(R.drawable.ic_step_current)
                    icon.setColorFilter(currentColor)
                    label.setTextColor(currentColor)
                    dateView.text = orderDate
                    dateView.setTextColor(primaryTextColor)
                    lineAfter?.setBackgroundColor(pendingColor)
                }
                else -> {
                    icon.setImageResource(R.drawable.ic_step_pending)
                    icon.setColorFilter(pendingColor)
                    label.setTextColor(secondaryTextColor)
                    dateView.text = "—"
                    dateView.setTextColor(secondaryTextColor)
                    lineAfter?.setBackgroundColor(pendingColor)
                }
            }
        }

        binding.tvStepProcessingLabel.text = getString(R.string.lbl_confirmed)
        bindTimelineStep(1, binding.ivStepPending, binding.tvStepPendingLabel, binding.tvStepPendingDate, binding.lineAfterPending)
        bindTimelineStep(2, binding.ivStepProcessing, binding.tvStepProcessingLabel, binding.tvStepProcessingDate, binding.lineAfterProcessing)
        bindTimelineStep(3, binding.ivStepShipped, binding.tvStepShippedLabel, binding.tvStepShippedDate, binding.lineAfterShipped)
        bindTimelineStep(4, binding.ivStepDelivered, binding.tvStepDeliveredLabel, binding.tvStepDeliveredDate, null)

        // Price summary in TND
        val subtotal = (order.totalAmount - order.deliveryFee).coerceAtLeast(0.0)
        binding.tvSubtotalValue.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(subtotal)
        )
        binding.tvDeliveryFeeValue.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(order.deliveryFee)
        )
        binding.tvTotalValue.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(order.totalAmount)
        )

        binding.tvPaymentMethod.text = getString(R.string.lbl_cash_on_delivery)
        when (order.status) {
            OrderStatus.DELIVERED -> {
                binding.tvPaymentStatus.text = getString(R.string.lbl_delivered)
                binding.tvPaymentStatus.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.colorStatusDelivered)
                )
            }
            OrderStatus.CANCELLED -> {
                binding.tvPaymentStatus.text = getString(R.string.lbl_cancelled)
                binding.tvPaymentStatus.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.colorStatusCancelled)
                )
            }
            else -> {
                binding.tvPaymentStatus.text = getString(R.string.lbl_pending)
                binding.tvPaymentStatus.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.colorAccent)
                )
            }
        }

        if (order.items.isEmpty()) {
            binding.tvItemsCount.text = getString(R.string.order_items_unavailable)
            binding.rvOrderDetailItems.visibility = View.GONE
        } else {
            binding.tvItemsCount.text = "${order.items.sumOf { it.quantity }} ${getString(R.string.lbl_items)}"
            binding.rvOrderDetailItems.visibility = View.VISIBLE
            binding.rvOrderDetailItems.adapter = OrderBooksAdapter(order.items)
        }

        val canCancel = order.status != OrderStatus.DELIVERED && order.status != OrderStatus.CANCELLED
        binding.btnCancelOrder.visibility = if (canCancel) View.VISIBLE else View.GONE
        binding.btnCancelOrder.setOnClickListener { confirmCancelOrder(order) }
    }

    private fun confirmCancelOrder(order: Order) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.btn_cancel_order))
            .setMessage(getString(R.string.msg_cancel_order_confirm))
            .setNegativeButton(getString(R.string.lbl_cancel), null)
            .setPositiveButton(getString(R.string.btn_cancel_order)) { _, _ ->
                val uid = SessionManager(this).getCurrentUser().id
                lifecycleScope.launch {
                    val res = BookAppRepository.cancelOrder(this@OrderDetailActivity, uid, order.id)
                    res.onSuccess {
                        AppFeedback.showSuccess(binding.root, getString(R.string.msg_order_cancelled))
                        binding.btnCancelOrder.visibility = View.GONE
                        BookAppRepository.getOrderById(this@OrderDetailActivity, order.id)?.let {
                            bindOrder(it)
                        }
                    }.onFailure {
                        AppFeedback.showError(binding.root, getString(R.string.err_cannot_cancel_order))
                    }
                }
            }
            .show()
    }

    private class OrderBooksAdapter(
        private val items: List<CartItem>
    ) : RecyclerView.Adapter<OrderBooksAdapter.ViewHolder>() {

        inner class ViewHolder(val binding: ItemOrderDetailBookBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemOrderDetailBookBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val book = item.book
            val ctx = holder.itemView.context
            holder.binding.tvBookTitleDetail.text = book.title
            holder.binding.tvBookAuthorDetail.text = book.author
            holder.binding.tvBookUnitPrice.text = ctx.getString(
                R.string.lbl_currency_format,
                CartNotificationHelper.formatTnd(book.price)
            )
            holder.binding.tvBookQuantity.text = "x${item.quantity}"
            holder.binding.tvBookItemTotal.text = ctx.getString(
                R.string.lbl_currency_format,
                CartNotificationHelper.formatTnd(item.totalPrice)
            )

            if (book.coverUrl.isNotBlank()) {
                Glide.with(ctx)
                    .load(book.coverUrl)
                    .placeholder(R.drawable.ic_book_logo)
                    .error(R.drawable.ic_book_logo)
                    .centerCrop()
                    .into(holder.binding.ivBookCoverDetail)
            } else {
                holder.binding.ivBookCoverDetail.setImageResource(R.drawable.ic_book_logo)
            }
        }

        override fun getItemCount(): Int = items.size
    }

    companion object {
        const val EXTRA_ORDER_ID = "extra_order_id"
    }
}
