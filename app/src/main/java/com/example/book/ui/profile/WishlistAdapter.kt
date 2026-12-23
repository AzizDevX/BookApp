package com.example.book.ui.profile

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.databinding.ItemWishlistBinding
import com.example.book.model.Book
import com.example.book.util.CartNotificationHelper
import com.example.book.util.setStockAvailability

class WishlistAdapter(
    private val onBookClick: (Book) -> Unit,
    private val onAddToCartClick: (Book) -> Unit,
    private val onRemoveClick: (Book) -> Unit
) : ListAdapter<Book, WishlistAdapter.WishlistViewHolder>(BookDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WishlistViewHolder {
        val binding = ItemWishlistBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return WishlistViewHolder(binding)
    }

    override fun onBindViewHolder(holder: WishlistViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class WishlistViewHolder(
        private val binding: ItemWishlistBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(book: Book) {
            binding.tvWishlistTitle.text = book.title
            binding.tvWishlistAuthor.text = book.author
            binding.tvWishlistPrice.text = binding.root.context.getString(
                R.string.lbl_currency_format,
                CartNotificationHelper.formatTnd(book.price)
            )

            if (book.coverUrl.isNotBlank()) {
                Glide.with(binding.ivWishlistBook)
                    .load(book.coverUrl)
                    .placeholder(R.drawable.ic_book_logo)
                    .error(R.drawable.ic_book_logo)
                    .centerCrop()
                    .into(binding.ivWishlistBook)
            } else {
                binding.ivWishlistBook.setImageResource(R.drawable.ic_book_logo)
            }

            binding.root.setOnClickListener { onBookClick(book) }
            binding.btnMoveToCart.setStockAvailability(book.stockQuantity)
            binding.btnMoveToCart.setOnClickListener { onAddToCartClick(book) }
            binding.btnRemoveWishlist.setOnClickListener { onRemoveClick(book) }
        }
    }

    private class BookDiffCallback : DiffUtil.ItemCallback<Book>() {
        override fun areItemsTheSame(oldItem: Book, newItem: Book) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Book, newItem: Book) = oldItem == newItem
    }
}
