package com.example.book.ui.discover

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.databinding.ItemBookGridBinding
import com.example.book.model.Book
import com.example.book.util.CartNotificationHelper
import com.example.book.util.setStockAvailability

class BookGridAdapter(
    private val onBookClick: (Book) -> Unit,
    private val onAddToCartClick: (Book) -> Unit,
    private val onFavoriteClick: (Book) -> Unit
) : RecyclerView.Adapter<BookGridAdapter.ViewHolder>() {

    private val items = mutableListOf<Book>()
    private val favoriteIds = mutableSetOf<String>()

    fun submitList(books: List<Book>, favIds: Set<String> = favoriteIds) {
        items.clear()
        items.addAll(books)
        favoriteIds.clear()
        favoriteIds.addAll(favIds)
        notifyDataSetChanged()
    }

    fun updateFavorites(favIds: Set<String>) {
        favoriteIds.clear()
        favoriteIds.addAll(favIds)
        notifyDataSetChanged()
    }

    inner class ViewHolder(val binding: ItemBookGridBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemBookGridBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val book = items[position]
        val ctx = holder.itemView.context

        holder.binding.tvBookTitle.text = book.title
        holder.binding.tvBookAuthor.text = book.author
        holder.binding.tvBookPrice.text = ctx.getString(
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
