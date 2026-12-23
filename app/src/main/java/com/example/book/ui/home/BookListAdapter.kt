package com.example.book.ui.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.databinding.ItemBookCardBinding
import com.example.book.model.Book
import com.example.book.util.CartNotificationHelper
import com.example.book.util.setStockAvailability

class BookListAdapter(
    private val onBookClick: (Book) -> Unit,
    private val onAddToCartClick: (Book) -> Unit,
    private val onFavoriteClick: (Book) -> Unit
) : RecyclerView.Adapter<BookListAdapter.ViewHolder>() {

    private val items = mutableListOf<Book>()
    private val favoriteIds = mutableSetOf<String>()

    fun submitList(books: List<Book>) {
        items.clear()
        items.addAll(books)
        notifyDataSetChanged()
    }

    fun updateFavorites(favIds: Set<String>) {
        favoriteIds.clear()
        favoriteIds.addAll(favIds)
        notifyDataSetChanged()
    }

    inner class ViewHolder(val binding: ItemBookCardBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemBookCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val book = items[position]
        val ctx = holder.itemView.context

        holder.binding.tvTitle.text = book.title
        holder.binding.tvAuthor.text = book.author
        holder.binding.tvDescription.text = book.description
        holder.binding.chipCategory.text = book.category
        holder.binding.tvPrice.text = ctx.getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(book.price)
        )

        if (book.coverUrl.isNotBlank()) {
            Glide.with(ctx)
                .load(book.coverUrl)
                .placeholder(R.drawable.ic_book_logo)
                .error(R.drawable.ic_book_logo)
                .centerCrop()
                .into(holder.binding.ivBookCover)
        } else {
            holder.binding.ivBookCover.setImageResource(R.drawable.ic_book_logo)
        }

        val isFav = favoriteIds.contains(book.id)
        holder.binding.btnFavorite.alpha = if (isFav) 1.0f else 0.45f

        holder.binding.root.setOnClickListener { onBookClick(book) }
        holder.binding.btnAddToCart.setStockAvailability(book.stockQuantity)
        holder.binding.btnAddToCart.setOnClickListener { onAddToCartClick(book) }
        holder.binding.btnFavorite.setOnClickListener { onFavoriteClick(book) }
    }

    override fun getItemCount(): Int = items.size
}
