package com.example.book.ui.admin

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityAdminDashboardBinding
import com.example.book.databinding.ViewAdminBookCoverBinding
import com.example.book.model.Book
import com.example.book.model.Order
import com.example.book.model.OrderStatus
import com.example.book.model.User
import com.example.book.ui.auth.LoginActivity
import com.example.book.ui.base.BaseActivity
import com.example.book.ui.profile.SettingsActivity
import com.example.book.util.BookCoverLookup
import com.example.book.util.CartNotificationHelper
import com.example.book.util.SessionManager
import com.example.book.util.WhatsAppService
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

class AdminDashboardActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private var gallerySelectionHandler: ((Uri) -> Unit)? = null
    private val galleryPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val handler = gallerySelectionHandler
        gallerySelectionHandler = null
        if (uri != null) handler?.invoke(uri)
    }

    private fun localCoverFile(coverUrl: String): File? {
        val uri = Uri.parse(coverUrl)
        if (uri.scheme != "file") return null
        val path = uri.path ?: return null
        return try {
            val coverDirectory = File(filesDir, "book_covers").canonicalFile
            File(path).canonicalFile.takeIf { it.parentFile == coverDirectory }
        } catch (_: IOException) {
            null
        }
    }

    private lateinit var binding: ActivityAdminDashboardBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var adapter: AdminDashboardAdapter

    private enum class AdminTab { BOOKS, ORDERS, USERS }

    private var allBooks: List<Book> = emptyList()
    private var allOrders: List<Order> = emptyList()
    private var allUsers: List<User> = emptyList()
    private var orderCount = 0
    private var totalRevenue = 0.0
    private var currentTab = AdminTab.BOOKS
    private var searchQuery = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionManager = SessionManager(this)
        if (!sessionManager.isLoggedIn() || !sessionManager.isAdminSession()) {
            openLogin()
            return
        }

        binding = ActivityAdminDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.adminHeader, bottomView = binding.adminScroll)

        adapter = AdminDashboardAdapter(
            onEditBook = ::showBookEditor,
            onDeleteBook = ::confirmDeleteBook,
            onChangeOrderStatus = ::showOrderStatusDialog,
            onDeleteOrder = ::confirmDeleteOrder,
            onDeleteUser = ::confirmDeleteUser
        )
        binding.rvAdminItems.layoutManager = LinearLayoutManager(this)
        binding.rvAdminItems.adapter = adapter

        binding.btnAdminSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.btnAdminLogout.setOnClickListener {
            sessionManager.logout()
            openLogin()
        }
        binding.btnAddBook.setOnClickListener { showBookEditor(null) }
        binding.btnAdminSalesStatistics.setOnClickListener {
            startActivity(Intent(this, AdminSalesStatisticsActivity::class.java))
        }
        binding.btnBooksTab.setOnClickListener { selectTab(AdminTab.BOOKS) }
        binding.btnOrdersTab.setOnClickListener { selectTab(AdminTab.ORDERS) }
        binding.btnUsersTab.setOnClickListener { selectTab(AdminTab.USERS) }
        binding.cardMetricOrders.setOnClickListener { selectTab(AdminTab.ORDERS) }
        binding.etAdminSearch.doAfterTextChanged {
            searchQuery = it?.toString()?.trim().orEmpty()
            renderItems()
        }

        selectTab(AdminTab.BOOKS)
        observeAdminData()
    }

    private fun observeAdminData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    BookAppRepository.observeBooks(this@AdminDashboardActivity).collect { books ->
                        allBooks = books
                        binding.tvMetricBooks.text = books.size.toString()
                        renderItems()
                    }
                }
                launch {
                    BookAppRepository.observeAdminUsers(this@AdminDashboardActivity).collect { users ->
                        allUsers = users
                        binding.tvMetricUsers.text = users.size.toString()
                        renderItems()
                    }
                }
                launch {
                    BookAppRepository.observeAllOrders(this@AdminDashboardActivity).collect { orders ->
                        allOrders = orders
                        orderCount = orders.size
                        totalRevenue = orders
                            .filter { it.status != OrderStatus.CANCELLED }
                            .sumOf { it.totalAmount }
                        binding.tvMetricOrders.text = orderCount.toString()
                        binding.tvMetricRevenue.text = getString(
                            R.string.lbl_currency_format,
                            CartNotificationHelper.formatTnd(totalRevenue)
                        )
                        if (currentTab == AdminTab.ORDERS) {
                            renderItems()
                        }
                    }
                }
            }
        }
    }

    private fun selectTab(tab: AdminTab) {
        currentTab = tab
        val selectedColor = getColor(R.color.colorPrimary)
        val unselectedColor = getColor(R.color.colorSurface)
        val selectedText = getColor(R.color.colorWhite)
        val unselectedText = getColor(R.color.colorPrimary)
        val dividerColor = getColor(R.color.colorDivider)

        fun styleTab(btn: com.google.android.material.button.MaterialButton, active: Boolean) {
            btn.backgroundTintList = ColorStateList.valueOf(if (active) selectedColor else unselectedColor)
            btn.setTextColor(if (active) selectedText else unselectedText)
            btn.strokeColor = ColorStateList.valueOf(if (active) selectedColor else dividerColor)
        }

        styleTab(binding.btnBooksTab, tab == AdminTab.BOOKS)
        styleTab(binding.btnOrdersTab, tab == AdminTab.ORDERS)
        styleTab(binding.btnUsersTab, tab == AdminTab.USERS)

        binding.tvListHeading.setText(
            when (tab) {
                AdminTab.BOOKS -> R.string.admin_books
                AdminTab.ORDERS -> R.string.admin_orders
                AdminTab.USERS -> R.string.admin_users
            }
        )
        binding.btnAddBook.visibility = if (tab == AdminTab.BOOKS) View.VISIBLE else View.GONE
        binding.tilAdminSearch.hint = getString(
            when (tab) {
                AdminTab.BOOKS -> R.string.admin_search_hint
                AdminTab.ORDERS -> R.string.admin_search_orders_hint
                AdminTab.USERS -> R.string.admin_search_users_hint
            }
        )
        binding.etAdminSearch.setText("")
        searchQuery = ""
        renderItems()
    }

    private fun renderItems() {
        val query = searchQuery.lowercase(Locale.ROOT)
        when (currentTab) {
            AdminTab.BOOKS -> {
                val filtered = allBooks.filter {
                    it.title.lowercase(Locale.ROOT).contains(query) ||
                        it.author.lowercase(Locale.ROOT).contains(query) ||
                        it.category.lowercase(Locale.ROOT).contains(query)
                }
                adapter.submitBooks(filtered)
                binding.tvAdminEmpty.setText(
                    if (allBooks.isEmpty()) R.string.admin_no_books else R.string.admin_no_matching_books
                )
                binding.tvAdminEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
                binding.rvAdminItems.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
            }
            AdminTab.ORDERS -> {
                val filtered = allOrders.filter {
                    it.orderNumber.lowercase(Locale.ROOT).contains(query) ||
                        it.recipientName.lowercase(Locale.ROOT).contains(query) ||
                        it.recipientPhone.lowercase(Locale.ROOT).contains(query) ||
                        it.status.name.lowercase(Locale.ROOT).contains(query) ||
                        it.deliveryAddress.lowercase(Locale.ROOT).contains(query)
                }
                adapter.submitOrders(filtered)
                binding.tvAdminEmpty.setText(
                    if (allOrders.isEmpty()) R.string.admin_no_orders else R.string.admin_no_matching_orders
                )
                binding.tvAdminEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
                binding.rvAdminItems.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
            }
            AdminTab.USERS -> {
                val filtered = allUsers.filter {
                    it.fullName.lowercase(Locale.ROOT).contains(query) ||
                        it.email.lowercase(Locale.ROOT).contains(query) ||
                        it.phone.lowercase(Locale.ROOT).contains(query)
                }
                adapter.submitUsers(filtered)
                binding.tvAdminEmpty.setText(
                    if (allUsers.isEmpty()) R.string.admin_no_users else R.string.admin_no_matching_users
                )
                binding.tvAdminEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
                binding.rvAdminItems.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    private fun showOrderStatusDialog(order: Order) {
        val statuses = listOf(
            OrderStatus.PENDING to getString(R.string.lbl_pending),
            OrderStatus.PROCESSING to "${getString(R.string.lbl_confirmed)} / ${getString(R.string.lbl_processing)}",
            OrderStatus.SHIPPED to getString(R.string.lbl_shipped),
            OrderStatus.DELIVERED to getString(R.string.lbl_delivered),
            OrderStatus.CANCELLED to getString(R.string.lbl_cancelled)
        )
        val labels = statuses.map { it.second }.toTypedArray()
        val currentIdx = statuses.indexOfFirst { it.first == order.status }.coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle("${getString(R.string.admin_select_order_status)} (${order.orderNumber})")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                val (newStatus, statusLabel) = statuses[which]
                dialog.dismiss()
                if (newStatus == order.status) return@setSingleChoiceItems

                lifecycleScope.launch {
                    val result = BookAppRepository.updateOrderStatus(
                        context = this@AdminDashboardActivity,
                        orderId = order.id,
                        newStatus = newStatus
                    )
                    result.onSuccess { updatedOrder ->
                        val waResult = if (updatedOrder.recipientPhone.isNotBlank()) {
                            WhatsAppService.sendOrderStatusUpdate(
                                phone = updatedOrder.recipientPhone,
                                orderNumber = updatedOrder.orderNumber,
                                recipientName = updatedOrder.recipientName,
                                newStatus = newStatus,
                                totalTnd = updatedOrder.totalAmount,
                                deliveryAddress = updatedOrder.deliveryAddress
                            )
                        } else {
                            WhatsAppService.WhatsAppResult(false)
                        }
                        if (!waResult.sentOverApi &&
                            !WhatsAppService.isCloudApiConfigured() &&
                            updatedOrder.recipientPhone.isNotBlank()
                        ) {
                            WhatsAppService.openWhatsAppStatusIntent(
                                context = this@AdminDashboardActivity,
                                phone = updatedOrder.recipientPhone,
                                orderNumber = updatedOrder.orderNumber,
                                recipientName = updatedOrder.recipientName,
                                newStatus = newStatus,
                                totalTnd = updatedOrder.totalAmount,
                                deliveryAddress = updatedOrder.deliveryAddress
                            )
                        }
                        val statusMsg = when {
                            waResult.sentOverApi ->
                                getString(
                                    R.string.admin_order_whatsapp_sent,
                                    updatedOrder.orderNumber,
                                    statusLabel,
                                    updatedOrder.recipientPhone
                                )
                            !waResult.errorDetail.isNullOrBlank() ->
                                "${getString(R.string.admin_order_status_updated, updatedOrder.orderNumber, statusLabel)} (${waResult.errorDetail})"
                            else ->
                                getString(R.string.admin_order_status_updated, updatedOrder.orderNumber, statusLabel)
                        }
                        Snackbar.make(binding.root, statusMsg, Snackbar.LENGTH_LONG).show()
                    }.onFailure {
                        Snackbar.make(binding.root, R.string.admin_action_failed, Snackbar.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton(R.string.lbl_cancel, null)
            .show()
    }

    private fun confirmDeleteOrder(order: Order) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.admin_delete_order_title)
            .setMessage(getString(R.string.admin_delete_order_message, order.orderNumber))
            .setNegativeButton(R.string.lbl_cancel, null)
            .setPositiveButton(R.string.lbl_delete) { _, _ ->
                lifecycleScope.launch {
                    BookAppRepository.deleteOrder(this@AdminDashboardActivity, order.id)
                        .onSuccess {
                            Snackbar.make(binding.root, R.string.admin_order_deleted, Snackbar.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Snackbar.make(binding.root, R.string.admin_action_failed, Snackbar.LENGTH_SHORT).show()
                        }
                }
            }
            .show()
    }

    private fun showBookEditor(book: Book?) {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(4), dp(8), 0)
        }
        val titleField = addInput(fields, getString(R.string.admin_book_title), book?.title.orEmpty())
        val authorField = addInput(fields, getString(R.string.admin_book_author), book?.author.orEmpty())
        val priceField = addInput(
            fields,
            getString(R.string.admin_book_price),
            book?.price?.let { CartNotificationHelper.formatTnd(it) }.orEmpty(),
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        val categoryField = addCategoryDropdown(fields, book?.category.orEmpty())
        val coverBinding = ViewAdminBookCoverBinding.inflate(layoutInflater)
        fields.addView(coverBinding.root)
        val descriptionField = addInput(
            fields,
            getString(R.string.lbl_description),
            book?.description.orEmpty(),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            minLines = 2
        )
        val stockField = addInput(
            fields,
            getString(R.string.admin_book_stock_quantity),
            book?.stockQuantity?.toString() ?: "0",
            InputType.TYPE_CLASS_NUMBER
        )

        var currentCoverUrl = book?.coverUrl.orEmpty()
        var pendingCoverFile: File? = null
        var coverWasManuallySelected = false
        var coverLookupJob: Job? = null
        var bookSaved = false
        if (currentCoverUrl.isNotBlank()) {
            coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_existing)
        }

        val dialogContent = NestedScrollView(this).apply {
            addView(fields)
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (book == null) R.string.admin_add_book else R.string.admin_edit_book)
            .setView(dialogContent)
            .setNegativeButton(R.string.lbl_cancel, null)
            .setPositiveButton(R.string.btn_save_changes, null)
            .create()

        fun scheduleCoverLookup() {
            if (coverWasManuallySelected) return
            val title = titleField.input.text?.toString()?.trim().orEmpty()
            val author = authorField.input.text?.toString()?.trim().orEmpty()
            if (title.isBlank() || author.isBlank()) return

            coverLookupJob?.cancel()
            pendingCoverFile?.delete()
            pendingCoverFile = null
            currentCoverUrl = ""
            renderCoverPreview(coverBinding, currentCoverUrl)
            coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_searching)
            coverLookupJob = lifecycleScope.launch {
                delay(COVER_LOOKUP_DEBOUNCE_MS)
                val result = BookCoverLookup.findCover(this@AdminDashboardActivity, title, author)
                if (!dialog.isShowing || coverWasManuallySelected) return@launch
                result.onSuccess { coverUrl ->
                    if (coverUrl.isNullOrBlank()) {
                        currentCoverUrl = ""
                        renderCoverPreview(coverBinding, currentCoverUrl)
                        coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_not_found)
                    } else {
                        pendingCoverFile?.delete()
                        pendingCoverFile = localCoverFile(coverUrl)
                        currentCoverUrl = coverUrl
                        renderCoverPreview(coverBinding, coverUrl)
                        coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_found)
                    }
                }.onFailure {
                    showCoverFailure(coverBinding, it)
                }
            }
        }

        titleField.input.doAfterTextChanged { scheduleCoverLookup() }
        authorField.input.doAfterTextChanged { scheduleCoverLookup() }
        coverBinding.btnChooseAdminCover.setOnClickListener {
            gallerySelectionHandler = { uri ->
                coverWasManuallySelected = true
                coverLookupJob?.cancel()
                coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_copying)
                lifecycleScope.launch {
                    val selectedFile = try {
                        withContext(Dispatchers.IO) { copyGalleryImage(uri) }
                    } catch (error: IOException) {
                        coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_gallery_failed)
                        return@launch
                    } catch (error: SecurityException) {
                        coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_gallery_failed)
                        return@launch
                    }
                    if (!dialog.isShowing) {
                        selectedFile.delete()
                        return@launch
                    }
                    pendingCoverFile?.delete()
                    pendingCoverFile = selectedFile
                    currentCoverUrl = Uri.fromFile(selectedFile).toString()
                    renderCoverPreview(coverBinding, currentCoverUrl)
                    coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_gallery_selected)
                }
            }
            galleryPicker.launch("image/*")
        }

        dialog.setOnDismissListener {
            coverLookupJob?.cancel()
            gallerySelectionHandler = null
            if (!bookSaved) pendingCoverFile?.delete()
        }

        dialog.setOnShowListener {
            if (currentCoverUrl.isNotBlank()) {
                val existingCoverUrl = currentCoverUrl
                val scheme = Uri.parse(existingCoverUrl).scheme
                if (scheme == "http" || scheme == "https") {
                    coverBinding.tvAdminCoverStatus.setText(R.string.admin_cover_searching)
                    coverLookupJob = lifecycleScope.launch {
                        val result = BookCoverLookup.cacheCover(
                            this@AdminDashboardActivity,
                            existingCoverUrl
                        )
                        if (!dialog.isShowing || currentCoverUrl != existingCoverUrl) {
                            result.onSuccess { localUrl -> localCoverFile(localUrl)?.delete() }
                            return@launch
                        }
                        result.onSuccess { localUrl ->
                            pendingCoverFile?.delete()
                            pendingCoverFile = localCoverFile(localUrl)
                            currentCoverUrl = localUrl
                            renderCoverPreview(coverBinding, localUrl)
                        }.onFailure { error ->
                            coverBinding.ivAdminCoverPreview.setImageResource(R.drawable.ic_book_logo)
                            showCoverFailure(coverBinding, error)
                        }
                    }
                } else {
                    renderCoverPreview(coverBinding, currentCoverUrl)
                }
            }
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            saveButton.setOnClickListener {
                val title = titleField.input.text?.toString()?.trim().orEmpty()
                val author = authorField.input.text?.toString()?.trim().orEmpty()
                val price = priceField.input.text?.toString()?.trim()
                    ?.replace(',', '.')
                    ?.toDoubleOrNull()
                val stockQuantity = stockField.input.text?.toString()?.trim()?.toIntOrNull()
                titleField.parentLayout.error = if (title.isBlank()) getString(R.string.err_field_required) else null
                authorField.parentLayout.error = if (author.isBlank()) getString(R.string.err_field_required) else null
                priceField.parentLayout.error =
                    if (price == null || price <= 0.0) getString(R.string.admin_invalid_price) else null
                stockField.parentLayout.error =
                    if (stockQuantity == null || stockQuantity < 0) getString(R.string.admin_invalid_stock_quantity) else null
                categoryField.parentLayout.error =
                    if (categoryField.selectedCategory.isBlank()) getString(R.string.err_field_required) else null
                if (title.isBlank() || author.isBlank() || price == null || price <= 0.0 || stockQuantity == null || stockQuantity < 0 ||
                    categoryField.selectedCategory.isBlank()
                ) return@setOnClickListener

                val updatedBook = Book(
                    id = book?.id ?: "bk_${UUID.randomUUID()}",
                    title = title,
                    author = author,
                    price = price,
                    coverUrl = currentCoverUrl,
                    description = descriptionField.input.text?.toString().orEmpty(),
                    category = categoryField.selectedCategory,
                    pages = book?.pages ?: 0,
                    language = book?.language ?: "EN",
                    rating = book?.rating ?: 0f,
                    stockQuantity = stockQuantity,
                    inStock = stockQuantity > 0
                )
                saveButton.isEnabled = false
                dialog.setCancelable(false)
                lifecycleScope.launch {
                    val result = BookAppRepository.saveAdminBook(this@AdminDashboardActivity, updatedBook)
                    if (result.isSuccess) {
                        bookSaved = true
                        pendingCoverFile = null
                        showResult(result, R.string.admin_book_saved)
                        dialog.dismiss()
                    } else {
                        showResult(result, R.string.admin_book_saved)
                        saveButton.isEnabled = true
                        dialog.setCancelable(true)
                    }
                }
            }
        }
        dialog.show()
        if (currentCoverUrl.isBlank()) scheduleCoverLookup()
    }

    private fun renderCoverPreview(binding: ViewAdminBookCoverBinding, coverUrl: String) {
        if (coverUrl.isBlank()) {
            binding.ivAdminCoverPreview.setImageResource(R.drawable.ic_book_logo)
        } else {
            Glide.with(this)
                .load(coverUrl)
                .placeholder(R.drawable.ic_book_logo)
                .error(R.drawable.ic_book_logo)
                .listener(object : RequestListener<Drawable> {
                    override fun onLoadFailed(
                        error: GlideException?,
                        model: Any?,
                        target: Target<Drawable>,
                        isFirstResource: Boolean
                    ): Boolean {
                        binding.tvAdminCoverStatus.setText(R.string.admin_cover_image_failed)
                        return false
                    }

                    override fun onResourceReady(
                        resource: Drawable,
                        model: Any,
                        target: Target<Drawable>,
                        dataSource: DataSource,
                        isFirstResource: Boolean
                    ): Boolean {
                        binding.tvAdminCoverStatus.setText(R.string.admin_cover_image_loaded)
                        return false
                    }
                })
                .centerCrop()
                .into(binding.ivAdminCoverPreview)
        }
    }

    private fun showCoverFailure(binding: ViewAdminBookCoverBinding, error: Throwable) {
        Log.w(TAG_COVER_LOOKUP, "Cover lookup or download failed", error)
        binding.tvAdminCoverStatus.text = getString(
            R.string.admin_cover_failure_detail,
            getString(R.string.admin_cover_search_failed),
            error.localizedMessage ?: error.javaClass.simpleName
        )
    }

    private fun copyGalleryImage(uri: Uri): File {
        val directory = File(filesDir, "book_covers")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the book cover directory")
        }
        val destination = File(directory, "${UUID.randomUUID()}.image")
        try {
            val source = contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open the selected image")
            source.use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
            return destination
        } catch (error: IOException) {
            destination.delete()
            throw error
        } catch (error: SecurityException) {
            destination.delete()
            throw error
        }
    }

    private fun addInput(
        container: LinearLayout,
        hint: String,
        value: String,
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        minLines: Int = 1
    ): BookInput {
        val layout = TextInputLayout(this).apply {
            this.hint = hint
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            setBoxCornerRadii(
                dp(10).toFloat(),
                dp(10).toFloat(),
                dp(10).toFloat(),
                dp(10).toFloat()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        val input = TextInputEditText(this).apply {
            setText(value)
            this.inputType = inputType
            this.minLines = minLines
            if (minLines > 1) setSingleLine(false) else setSingleLine(true)
        }
        layout.addView(
            input,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        container.addView(layout)
        return BookInput(layout, input)
    }

    private fun addCategoryDropdown(container: LinearLayout, currentCategory: String): BookCategoryInput {
        val categories = listOf(
            CategoryChoice("Fiction", getString(R.string.cat_fiction)),
            CategoryChoice("Science", getString(R.string.cat_science)),
            CategoryChoice("History", getString(R.string.cat_history)),
            CategoryChoice("Art", getString(R.string.cat_art)),
            CategoryChoice("Kids", getString(R.string.cat_kids)),
            CategoryChoice("Romance", getString(R.string.cat_romance)),
            CategoryChoice("Tech", getString(R.string.cat_tech))
        )
        val currentValue = currentCategory.split(",").firstOrNull()?.trim().orEmpty()
        val selected = categories.firstOrNull {
            it.value.equals(currentValue, ignoreCase = true) ||
                it.label.equals(currentValue, ignoreCase = true)
        }
        var selectedCategory = selected?.value.orEmpty()

        val layout = TextInputLayout(this).apply {
            hint = getString(R.string.admin_book_category)
            endIconMode = TextInputLayout.END_ICON_DROPDOWN_MENU
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            setBoxCornerRadii(
                dp(10).toFloat(),
                dp(10).toFloat(),
                dp(10).toFloat(),
                dp(10).toFloat()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        val input = MaterialAutoCompleteTextView(this).apply {
            setAdapter(
                ArrayAdapter(
                    this@AdminDashboardActivity,
                    android.R.layout.simple_dropdown_item_1line,
                    categories.map { it.label }
                )
            )
            setText(selected?.label.orEmpty(), false)
            threshold = 0
            keyListener = null
        }
        input.setOnItemClickListener { _, _, position, _ ->
            selectedCategory = categories[position].value
            layout.error = null
        }
        layout.addView(
            input,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        container.addView(layout)
        return BookCategoryInput(layout) { selectedCategory }
    }

    private fun confirmDeleteBook(book: Book) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.admin_delete_book_title)
            .setMessage(getString(R.string.admin_delete_book_message, book.title))
            .setNegativeButton(R.string.lbl_cancel, null)
            .setPositiveButton(R.string.lbl_delete) { _, _ ->
                lifecycleScope.launch {
                    val result = BookAppRepository.deleteAdminBook(this@AdminDashboardActivity, book.id)
                    showResult(result, R.string.admin_book_deleted)
                }
            }
            .show()
    }

    private fun confirmDeleteUser(user: User) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.admin_delete_user_title)
            .setMessage(getString(R.string.admin_delete_user_message, user.fullName))
            .setNegativeButton(R.string.lbl_cancel, null)
            .setPositiveButton(R.string.lbl_delete) { _, _ ->
                lifecycleScope.launch {
                    val result = BookAppRepository.deleteAdminUser(this@AdminDashboardActivity, user.id)
                    showResult(result, R.string.admin_user_deleted)
                }
            }
            .show()
    }

    private fun showResult(result: Result<Unit>, successMessage: Int) {
        result.onSuccess {
            Snackbar.make(binding.root, successMessage, Snackbar.LENGTH_SHORT).show()
        }.onFailure { error ->
            Snackbar.make(
                binding.root,
                error.localizedMessage ?: getString(R.string.admin_action_failed),
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    private fun openLogin() {
        startActivity(Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class BookInput(val parentLayout: TextInputLayout, val input: EditText)

    private data class CategoryChoice(val value: String, val label: String)

    private data class BookCategoryInput(
        val parentLayout: TextInputLayout,
        private val currentSelection: () -> String
    ) {
        val selectedCategory: String get() = currentSelection()
    }

    private companion object {
        const val COVER_LOOKUP_DEBOUNCE_MS = 650L
        const val TAG_COVER_LOOKUP = "BookCoverLookup"
    }
}
