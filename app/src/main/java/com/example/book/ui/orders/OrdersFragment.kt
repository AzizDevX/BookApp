package com.example.book.ui.orders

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
import com.example.book.databinding.FragmentOrdersBinding
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import com.example.book.util.AppFeedback
import com.example.book.util.ScrollAnimationHelper
import com.example.book.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch

class OrdersFragment : Fragment() {

    private var _binding: FragmentOrdersBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager
    private lateinit var ordersAdapter: OrdersAdapter
    private var allOrders: List<Order> = emptyList()
    private var selectedTabIndex: Int = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOrdersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())

        ordersAdapter = OrdersAdapter(
            onOrderClick = { order ->
                val intent = Intent(requireContext(), OrderDetailActivity::class.java).apply {
                    putExtra(OrderDetailActivity.EXTRA_ORDER_ID, order.id)
                }
                startActivity(intent)
            },
            onCancelClick = { order -> confirmCancelOrder(order) }
        )

        binding.rvOrders.layoutManager = LinearLayoutManager(requireContext())
        binding.rvOrders.adapter = ordersAdapter
        ScrollAnimationHelper.attachRecyclerViewScrollAnimation(binding.rvOrders)

        binding.btnShopNow.setOnClickListener {
            (activity as? MainActivity)?.switchTab(R.id.nav_home)
        }

        binding.tabLayoutOrders.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                selectedTabIndex = tab?.position ?: 0
                applyFilter()
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        observeOrders()
    }

    private fun observeOrders() {
        val user = sessionManager.getCurrentUser()
        if (user.id.isBlank()) {
            showEmptyState(true)
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            BookAppRepository.seedSampleOrdersIfEmpty(
                context = requireContext(),
                userId = user.id,
                recipientName = user.fullName,
                recipientPhone = user.phone
            )
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                BookAppRepository.observeOrders(requireContext(), user.id).collect { orders ->
                    allOrders = orders
                    if (_binding != null) {
                        applyFilter()
                    }
                }
            }
        }
    }

    private fun applyFilter() {
        val filtered = when (selectedTabIndex) {
            1 -> allOrders.filter {
                it.status == OrderStatus.PENDING ||
                    it.status == OrderStatus.PROCESSING ||
                    it.status == OrderStatus.SHIPPED ||
                    it.status == OrderStatus.OUT_FOR_DELIVERY
            }
            2 -> allOrders.filter { it.status == OrderStatus.DELIVERED }
            3 -> allOrders.filter { it.status == OrderStatus.CANCELLED }
            else -> allOrders
        }

        ordersAdapter.submitList(filtered)
        showEmptyState(filtered.isEmpty())
    }

    private fun confirmCancelOrder(order: Order) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.btn_cancel_order))
            .setMessage(getString(R.string.msg_cancel_order_confirm))
            .setNegativeButton(getString(R.string.lbl_cancel), null)
            .setPositiveButton(getString(R.string.btn_cancel_order)) { _, _ ->
                val uid = sessionManager.getCurrentUser().id
                viewLifecycleOwner.lifecycleScope.launch {
                    BookAppRepository.cancelOrder(requireContext(), uid, order.id)
                        .onSuccess {
                            if (_binding != null) {
                                AppFeedback.showSuccess(binding.root, getString(R.string.msg_order_cancelled))
                            }
                        }
                        .onFailure {
                            if (_binding != null) {
                                AppFeedback.showError(binding.root, getString(R.string.err_cannot_cancel_order))
                            }
                        }
                }
            }
            .show()
    }

    private fun showEmptyState(empty: Boolean) {
        binding.layoutEmptyState.visibility = if (empty) View.VISIBLE else View.GONE
        binding.rvOrders.visibility = if (empty) View.GONE else View.VISIBLE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
