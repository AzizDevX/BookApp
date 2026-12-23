package com.example.book.ui.admin

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.databinding.ItemAdminBookBinding
import com.example.book.databinding.ItemAdminOrderBinding
import com.example.book.databinding.ItemAdminUserBinding
import com.example.book.model.Book
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import com.example.book.model.User
import com.example.book.util.CartNotificationHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdminDashboardAdapter(
    private val onEditBook: (Book) -> Unit,
    private val onDeleteBook: (Book) -> Unit,
    private val onChangeOrderStatus: (Order) -> Unit,
    private val onDeleteOrder: (Order) -> Unit,
    private val onDeleteUser: (User) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private enum class Mode { BOOKS, ORDERS, USERS }

    private var books: List<Book> = emptyList()
    private var orders: List<Order> = emptyList()
    private var users: List<User> = emptyList()
    private var mode: Mode = Mode.BOOKS
    private val dateFormatter = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())

    fun submitBooks(items: List<Book>) {
        mode = Mode.BOOKS
        books = items
        notifyDataSetChanged()
    }

    fun submitOrders(items: List<Order>) {
        mode = Mode.ORDERS
        orders = items
        notifyDataSetChanged()
    }

    fun submitUsers(items: List<User>) {
        mode = Mode.USERS
        users = items
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (mode) {
        Mode.BOOKS -> TYPE_BOOK
        Mode.ORDERS -> TYPE_ORDER
        Mode.USERS -> TYPE_USER
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_BOOK -> BookViewHolder(ItemAdminBookBinding.inflate(inflater, parent, false))
            TYPE_ORDER -> OrderViewHolder(ItemAdminOrderBinding.inflate(inflater, parent, false))
            else -> UserViewHolder(ItemAdminUserBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is BookViewHolder -> bindBook(holder, books[position])
            is OrderViewHolder -> bindOrder(holder, orders[position])
            is UserViewHolder -> bindUser(holder, users[position])
        }
    }

    private fun bindBook(holder: BookViewHolder, book: Book) {
        val context = holder.binding.root.context
        holder.binding.tvAdminBookTitle.text = book.title
        holder.binding.tvAdminBookMeta.text = listOf(book.author, book.category.ifBlank {
            context.getString(R.string.admin_uncategorized)
        }).joinToString(" • ")
        holder.binding.tvAdminBookPrice.text = context.getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(book.price)
        )
        holder.binding.tvAdminBookStock.text = context.getString(
            R.string.admin_book_stock_count,
            book.stockQuantity
        )
        holder.binding.tvAdminBookStock.setTextColor(
            context.getColor(if (book.stockQuantity > 0) R.color.colorSuccess else R.color.colorError)
        )
        if (book.coverUrl.isNotBlank()) {
            Glide.with(context)
                .load(book.coverUrl)
                .placeholder(R.drawable.ic_book_logo)
                .error(R.drawable.ic_book_logo)
                .centerCrop()
                .into(holder.binding.ivAdminCover)
        } else {
            holder.binding.ivAdminCover.setImageResource(R.drawable.ic_book_logo)
        }
        holder.binding.btnEditBook.setOnClickListener { onEditBook(book) }
        holder.binding.btnDeleteBook.setOnClickListener { onDeleteBook(book) }
    }

    private fun bindOrder(holder: OrderViewHolder, order: Order) {
        val ctx = holder.binding.root.context
        holder.binding.tvAdminOrderNumber.text = order.orderNumber.ifBlank {
            "#BK-${order.id.takeLast(6).uppercase()}"
        }
        holder.binding.tvAdminOrderCustomer.text = listOf(
            order.recipientName.ifBlank { "Customer" },
            order.recipientPhone
        ).filter { it.isNotBlank() }.joinToString(" • ")
        holder.binding.tvAdminOrderAddress.text = order.deliveryAddress
        val totalFormatted = ctx.getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(order.totalAmount)
        )
        holder.binding.tvAdminOrderMeta.text =
            "${dateFormatter.format(Date(order.createdAt))} • $totalFormatted"

        val (statusText, textColorRes, bgColorRes) = when (order.status) {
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
        holder.binding.tvAdminOrderStatus.text = statusText
        holder.binding.tvAdminOrderStatus.setTextColor(ContextCompat.getColor(ctx, textColorRes))
        holder.binding.tvAdminOrderStatus.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(ctx, bgColorRes))

        holder.binding.btnChangeStatus.setOnClickListener { onChangeOrderStatus(order) }
        holder.binding.btnDeleteOrder.setOnClickListener { onDeleteOrder(order) }
    }

    private fun bindUser(holder: UserViewHolder, user: User) {
        holder.binding.tvAdminUserName.text = user.fullName
        holder.binding.tvAdminUserEmail.text = user.email
        holder.binding.tvAdminUserPhone.text = user.phone.ifBlank {
            holder.itemView.context.getString(R.string.admin_no_phone)
        }
        holder.binding.btnDeleteUser.setOnClickListener { onDeleteUser(user) }
    }

    override fun getItemCount(): Int = when (mode) {
        Mode.BOOKS -> books.size
        Mode.ORDERS -> orders.size
        Mode.USERS -> users.size
    }

    private class BookViewHolder(val binding: ItemAdminBookBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class OrderViewHolder(val binding: ItemAdminOrderBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class UserViewHolder(val binding: ItemAdminUserBinding) :
        RecyclerView.ViewHolder(binding.root)

    private companion object {
        const val TYPE_BOOK = 0
        const val TYPE_ORDER = 1
        const val TYPE_USER = 2
    }
}
