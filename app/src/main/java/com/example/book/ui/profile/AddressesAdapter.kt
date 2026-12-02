package com.example.book.ui.profile

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.book.R
import com.example.book.databinding.ItemAddressBinding
import com.example.book.model.Address

class AddressesAdapter(
    private val onSetDefault: (Address) -> Unit,
    private val onEdit: (Address) -> Unit,
    private val onDelete: (Address) -> Unit
) : ListAdapter<Address, AddressesAdapter.AddressViewHolder>(AddressDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AddressViewHolder {
        val binding = ItemAddressBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return AddressViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AddressViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class AddressViewHolder(
        private val binding: ItemAddressBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(address: Address) {
            val ctx = binding.root.context
            binding.tvAddressLabel.text = when (address.label.lowercase()) {
                "home" -> ctx.getString(R.string.lbl_home)
                "work" -> ctx.getString(R.string.lbl_work)
                "other" -> ctx.getString(R.string.lbl_other)
                else -> address.label
            }
            binding.tvRecipientName.text = "${address.fullName} • ${address.phone}"
            binding.tvFullAddress.text = address.formattedSummary()

            if (address.isDefault) {
                binding.tvDefaultBadge.visibility = View.VISIBLE
                binding.btnSetDefault.visibility = View.GONE
                binding.cardAddress.strokeColor = ContextCompat.getColor(ctx, R.color.colorPrimary)
                binding.cardAddress.strokeWidth = (1.5f * ctx.resources.displayMetrics.density).toInt()
            } else {
                binding.tvDefaultBadge.visibility = View.GONE
                binding.btnSetDefault.visibility = View.VISIBLE
                binding.cardAddress.strokeColor = ContextCompat.getColor(ctx, R.color.colorCardBorder)
                binding.cardAddress.strokeWidth = (1f * ctx.resources.displayMetrics.density).toInt()
            }

            binding.btnSetDefault.setOnClickListener { onSetDefault(address) }
            binding.btnEditAddress.setOnClickListener { onEdit(address) }
            binding.btnDeleteAddress.setOnClickListener { onDelete(address) }
        }
    }

    private class AddressDiffCallback : DiffUtil.ItemCallback<Address>() {
        override fun areItemsTheSame(oldItem: Address, newItem: Address) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Address, newItem: Address) = oldItem == newItem
    }
}
