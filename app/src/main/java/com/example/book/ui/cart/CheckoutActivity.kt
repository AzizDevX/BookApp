package com.example.book.ui.cart

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityCheckoutBinding
import com.example.book.model.Address
import com.example.book.model.CartItem
import com.example.book.ui.base.BaseActivity
import com.example.book.ui.profile.AddAddressActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CartNotificationHelper
import com.example.book.util.SessionManager
import com.example.book.util.WhatsAppService
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CheckoutActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityCheckoutBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var itemsAdapter: CartAdapter

    private var currentStep = 1
    private var isPlacingOrder = false
    private var addresses: List<Address> = emptyList()
    private var selectedAddress: Address? = null
    private var cartItems: List<CartItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCheckoutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarCheckout, bottomView = binding.nestedScrollCheckout)

        sessionManager = SessionManager(this)
        binding.toolbarCheckout.setNavigationOnClickListener { finish() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentStep > 1) {
                    currentStep--
                    renderStep()
                } else {
                    finish()
                }
            }
        })

        itemsAdapter = CartAdapter(
            onQuantityChange = { _, _ -> },
            onRemove = { _ -> },
            readOnly = true
        )
        binding.rvCheckoutItems.layoutManager = LinearLayoutManager(this)
        binding.rvCheckoutItems.adapter = itemsAdapter

        setupStepButtons()
        setupAddressActions()
        observeCheckoutData()
        renderStep()
    }

    private fun setupStepButtons() {
        binding.btnPrevStep.setOnClickListener {
            if (currentStep > 1) {
                currentStep--
                renderStep()
            }
        }

        binding.btnNextStep.setOnClickListener {
            if (currentStep == 1) {
                if (selectedAddress == null) {
                    AppFeedback.showError(binding.root, getString(R.string.err_select_address_first))
                    return@setOnClickListener
                }
                currentStep = 2
                renderStep()
            } else if (currentStep == 2) {
                if (cartItems.isEmpty()) {
                    AppFeedback.showError(binding.root, getString(R.string.lbl_empty_cart))
                    return@setOnClickListener
                }
                currentStep = 3
                renderStep()
            }
        }

        binding.btnPlaceOrder.setOnClickListener { placeOrder() }
    }

    private fun setupAddressActions() {
        binding.btnAddAddress.setOnClickListener {
            startActivity(Intent(this, AddAddressActivity::class.java))
        }

        binding.btnChangeAddress.setOnClickListener {
            if (addresses.isEmpty()) {
                startActivity(Intent(this, AddAddressActivity::class.java))
                return@setOnClickListener
            }
            val labels = addresses.map {
                "${it.label} — ${it.fullName}\n${it.formattedSummary()}"
            }.toTypedArray()
            val checkedIdx = addresses.indexOfFirst { it.id == selectedAddress?.id }.coerceAtLeast(0)

            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.lbl_delivery_address))
                .setSingleChoiceItems(labels, checkedIdx) { dialog, which ->
                    selectedAddress = addresses[which]
                    bindSelectedAddress()
                    dialog.dismiss()
                }
                .setNeutralButton(getString(R.string.lbl_add_address)) { _, _ ->
                    startActivity(Intent(this, AddAddressActivity::class.java))
                }
                .show()
        }
    }

    private fun observeCheckoutData() {
        val uid = sessionManager.getCurrentUser().id
        if (uid.isBlank()) {
            finish()
            return
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    BookAppRepository.observeAddresses(this@CheckoutActivity, uid).collect { list ->
                        addresses = list
                        if (selectedAddress == null || list.none { it.id == selectedAddress?.id }) {
                            selectedAddress = list.firstOrNull { it.isDefault } ?: list.firstOrNull()
                        }
                        bindSelectedAddress()
                    }
                }
                launch {
                    BookAppRepository.observeCart(this@CheckoutActivity, uid).collect { items ->
                        if (isPlacingOrder) return@collect
                        cartItems = items
                        itemsAdapter.submitList(items)
                        bindTotals()
                    }
                }
            }
        }
    }

    private fun bindSelectedAddress() {
        val addr = selectedAddress
        if (addr == null) {
            binding.layoutSelectedAddress.visibility = View.GONE
            binding.btnAddAddress.visibility = View.VISIBLE
        } else {
            binding.layoutSelectedAddress.visibility = View.VISIBLE
            binding.btnAddAddress.visibility = View.GONE
            binding.tvAddressText.text = "${addr.fullName} (${addr.phone})\n${addr.formattedSummary()}"
        }
    }

    private fun bindTotals() {
        val subtotal = cartItems.sumOf { it.totalPrice }
        val deliveryFee = if (subtotal > 0.0) 7.0 else 0.0
        val total = subtotal + deliveryFee

        binding.tvCheckoutItemsTotal.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(subtotal)
        )
        binding.tvCheckoutDeliveryFee.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(deliveryFee)
        )
        binding.tvGrandTotalPrice.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(total)
        )
    }

    private fun renderStep() {
        binding.cardDeliveryAddress.visibility = if (currentStep == 1 || currentStep == 3) View.VISIBLE else View.GONE
        binding.cardPaymentMethod.visibility = if (currentStep == 2 || currentStep == 3) View.VISIBLE else View.GONE
        binding.cardOrderItems.visibility = if (currentStep == 3) View.VISIBLE else View.GONE
        binding.cardPriceSummary.visibility = if (currentStep == 3) View.VISIBLE else View.GONE

        binding.tvCheckoutStep.text = when (currentStep) {
            1 -> getString(R.string.lbl_step_1_address)
            2 -> getString(R.string.lbl_step_2_payment)
            else -> getString(R.string.lbl_step_3_review)
        }

        binding.btnPrevStep.visibility = if (currentStep > 1) View.VISIBLE else View.GONE
        binding.btnNextStep.visibility = if (currentStep < 3) View.VISIBLE else View.GONE
        binding.btnPlaceOrder.visibility = if (currentStep == 3) View.VISIBLE else View.GONE

        bindSelectedAddress()
        bindTotals()
    }

    private fun placeOrder() {
        val uid = sessionManager.getCurrentUser().id
        val addr = selectedAddress
        if (uid.isBlank() || addr == null || cartItems.isEmpty()) {
            AppFeedback.showError(binding.root, getString(R.string.err_select_address_first))
            return
        }

        val subtotal = cartItems.sumOf { it.totalPrice }
        val deliveryFee = 7.0
        val total = subtotal + deliveryFee

        isPlacingOrder = true
        binding.btnPlaceOrder.isEnabled = false
        binding.btnPrevStep.isEnabled = false
        lifecycleScope.launch {
            val result = BookAppRepository.placeOrderFromCart(
                context = this@CheckoutActivity,
                userId = uid,
                recipientName = addr.fullName,
                recipientPhone = addr.phone,
                deliveryAddress = addr.formattedSummary(),
                totalAmount = total,
                items = cartItems,
                deliveryFee = deliveryFee
            )

            result.onSuccess { order ->
                if (WhatsAppService.isCloudApiConfigured()) {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        WhatsAppService.sendOrderConfirmation(
                            phone = addr.phone,
                            orderNumber = order.orderNumber,
                            recipientName = addr.fullName,
                            totalTnd = total,
                            deliveryAddress = addr.formattedSummary()
                        )
                    }
                } else {
                    WhatsAppService.openWhatsAppChatIntent(
                        context = this@CheckoutActivity,
                        phone = addr.phone,
                        orderNumber = order.orderNumber,
                        recipientName = addr.fullName,
                        totalTnd = total,
                        deliveryAddress = addr.formattedSummary()
                    )
                }
                AppFeedback.showSuccess(binding.root, getString(R.string.lbl_order_placed))
                startActivity(
                    Intent(this@CheckoutActivity, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_SELECTED_TAB, R.id.nav_orders)
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                )
                finish()
            }.onFailure { err ->
                isPlacingOrder = false
                binding.btnPlaceOrder.isEnabled = true
                binding.btnPrevStep.isEnabled = true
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
}
