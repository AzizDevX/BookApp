package com.example.book.ui.cart

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.databinding.ItemCartBinding
import com.example.book.model.CartItem
import com.example.book.util.CartNotificationHelper

class CartAdapter(
    private val onQuantityChange: (CartItem, Int) -> Unit,
    private val onRemove: (CartItem) -> Unit,
    private val readOnly: Boolean = false
) : RecyclerView.Adapter<CartAdapter.ViewHolder>() {

    private val items = mutableListOf<CartItem>()

    fun submitList(cartItems: List<CartItem>) {
        items.clear()
        items.addAll(cartItems)
        notifyDataSetChanged()
    }

    inner class ViewHolder(val binding: ItemCartBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCartBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context
        val book = item.book

        holder.binding.tvCartItemTitle.text = book.title
        holder.binding.tvCartItemAuthor.text = book.author
        holder.binding.tvCartItemPrice.text = ctx.getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(book.price)
        )
        holder.binding.tvQuantity.text = item.quantity.toString()
        holder.binding.tvCartItemSubtotal.text = ctx.getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(item.totalPrice)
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

        if (readOnly) {
            holder.binding.btnQuantityMinus.visibility = View.GONE
            holder.binding.btnQuantityPlus.visibility = View.GONE
            holder.binding.btnRemoveItem.visibility = View.GONE
            holder.binding.tvQuantity.text = "x${item.quantity}"
        } else {
            holder.binding.btnQuantityMinus.visibility = View.VISIBLE
            holder.binding.btnQuantityPlus.visibility = View.VISIBLE
            holder.binding.btnRemoveItem.visibility = View.VISIBLE
            holder.binding.btnQuantityMinus.setOnClickListener {
                onQuantityChange(item, item.quantity - 1)
            }
            holder.binding.btnQuantityPlus.isEnabled = item.quantity < book.stockQuantity
            holder.binding.btnQuantityPlus.setOnClickListener {
                onQuantityChange(item, item.quantity + 1)
            }
            holder.binding.btnRemoveItem.setOnClickListener {
                onRemove(item)
            }
        }
    }

    override fun getItemCount(): Int = items.size
}
