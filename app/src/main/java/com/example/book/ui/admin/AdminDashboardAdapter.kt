package com.example.book.ui.admin

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.databinding.ItemAdminBookBinding
import com.example.book.databinding.ItemAdminUserBinding
import com.example.book.model.Book
import com.example.book.model.User
import com.example.book.util.CartNotificationHelper

class AdminDashboardAdapter(
    private val onEditBook: (Book) -> Unit,
    private val onDeleteBook: (Book) -> Unit,
    private val onDeleteUser: (User) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var books: List<Book> = emptyList()
    private var users: List<User> = emptyList()
    private var showingUsers = false

    fun submitBooks(items: List<Book>) {
        showingUsers = false
        books = items
        notifyDataSetChanged()
    }

    fun submitUsers(items: List<User>) {
        showingUsers = true
        users = items
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = if (showingUsers) TYPE_USER else TYPE_BOOK

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_BOOK) {
            BookViewHolder(ItemAdminBookBinding.inflate(inflater, parent, false))
        } else {
            UserViewHolder(ItemAdminUserBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is BookViewHolder) {
            val book = books[position]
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
        } else if (holder is UserViewHolder) {
            val user = users[position]
            holder.binding.tvAdminUserName.text = user.fullName
            holder.binding.tvAdminUserEmail.text = user.email
            holder.binding.tvAdminUserPhone.text = user.phone.ifBlank {
                holder.itemView.context.getString(R.string.admin_no_phone)
            }
            holder.binding.btnDeleteUser.setOnClickListener { onDeleteUser(user) }
        }
    }

    override fun getItemCount(): Int = if (showingUsers) users.size else books.size

    private class BookViewHolder(val binding: ItemAdminBookBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class UserViewHolder(val binding: ItemAdminUserBinding) :
        RecyclerView.ViewHolder(binding.root)

    private companion object {
        const val TYPE_BOOK = 0
        const val TYPE_USER = 1
    }
}
