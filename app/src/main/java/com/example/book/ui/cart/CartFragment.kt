package com.example.book.ui.cart

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.FragmentCartBinding
import com.example.book.model.CartItem
import com.example.book.util.AppFeedback
import com.example.book.util.CartNotificationHelper
import com.example.book.util.ScrollAnimationHelper
import com.example.book.util.SessionManager
import kotlinx.coroutines.launch

class CartFragment : Fragment() {

    private var _binding: FragmentCartBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager
    private lateinit var cartAdapter: CartAdapter
    private var currentItems: List<CartItem> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCartBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())
        val uid = sessionManager.getCurrentUser().id

        cartAdapter = CartAdapter(
            onQuantityChange = { item, newQty ->
                if (uid.isNotBlank()) {
                    viewLifecycleOwner.lifecycleScope.launch {
                        val result = BookAppRepository.updateCartQuantity(
                            requireContext(),
                            uid,
                            item.book.id,
                            newQty
                        )
                        if (result.isFailure && _binding != null) {
                            val error = result.exceptionOrNull()
                            AppFeedback.showError(
                                binding.root,
                                if (error?.message == "INSUFFICIENT_STOCK") {
                                    getString(R.string.err_insufficient_stock)
                                } else {
                                    error?.localizedMessage ?: getString(R.string.admin_action_failed)
                                }
                            )
                        }
                    }
                }
            },
            onRemove = { item ->
                if (uid.isNotBlank()) {
                    viewLifecycleOwner.lifecycleScope.launch {
                        BookAppRepository.removeFromCart(requireContext(), uid, item.book.id)
                    }
                }
            }
        )

        binding.rvCartItems.layoutManager = LinearLayoutManager(requireContext())
        binding.rvCartItems.adapter = cartAdapter
        ScrollAnimationHelper.attachRecyclerViewScrollAnimation(binding.rvCartItems)

        binding.btnBrowseBooks.setOnClickListener {
            (activity as? MainActivity)?.switchTab(R.id.nav_home)
        }

        binding.btnProceedCheckout.setOnClickListener {
            if (currentItems.isNotEmpty()) {
                startActivity(Intent(requireContext(), CheckoutActivity::class.java))
            }
        }

        observeCart(uid)
    }

    private fun observeCart(uid: String) {
        if (uid.isBlank()) {
            bindCartState(emptyList())
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                BookAppRepository.observeCart(requireContext(), uid).collect { items ->
                    currentItems = items
                    if (_binding != null) {
                        bindCartState(items)
                    }
                }
            }
        }
    }

    private fun bindCartState(items: List<CartItem>) {
        val isEmpty = items.isEmpty()
        binding.layoutEmptyCart.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.rvCartItems.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.cardOrderSummary.visibility = if (isEmpty) View.GONE else View.VISIBLE

        val totalCount = items.sumOf { it.quantity }
        binding.tvCartBadge.visibility = if (totalCount > 0) View.VISIBLE else View.GONE
        binding.tvCartBadge.text = totalCount.toString()

        cartAdapter.submitList(items)

        val subtotal = items.sumOf { it.totalPrice }
        val deliveryFee = if (subtotal > 0.0) 7.0 else 0.0
        val total = subtotal + deliveryFee

        binding.tvItemsPrice.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(subtotal)
        )
        binding.tvDeliveryPrice.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(deliveryFee)
        )
        binding.tvTotalPrice.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(total)
        )
    }

    private fun placeOrderFromCart() {
        val user = sessionManager.getCurrentUser()
        if (user.id.isBlank() || currentItems.isEmpty()) return

        val subtotal = currentItems.sumOf { it.totalPrice }
        val deliveryFee = 7.0
        val total = subtotal + deliveryFee

        viewLifecycleOwner.lifecycleScope.launch {
            val result = BookAppRepository.placeOrderFromCart(
                context = requireContext(),
                userId = user.id,
                recipientName = user.fullName.ifBlank { "Customer" },
                recipientPhone = user.phone.ifBlank { "+21655123456" },
                deliveryAddress = "Tunis, Tunisia",
                totalAmount = total,
                items = currentItems,
                deliveryFee = deliveryFee
            )
            result.onSuccess {
                AppFeedback.showSuccess(binding.root, getString(R.string.lbl_order_placed))
                (activity as? MainActivity)?.switchTab(R.id.nav_orders)
            }.onFailure { err ->
                AppFeedback.showError(
                    binding.root,
                    if (err.message == "INSUFFICIENT_STOCK") {
                        getString(R.string.err_insufficient_stock)
                    } else {
                        err.localizedMessage ?: "Order failed"
                    }
                )
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
