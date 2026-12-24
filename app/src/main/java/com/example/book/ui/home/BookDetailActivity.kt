package com.example.book.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityBookDetailBinding
import com.example.book.model.Book
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CartNotificationHelper
import com.example.book.util.SessionManager
import com.example.book.util.setStockAvailability
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class BookDetailActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityBookDetailBinding
    private var isExpanded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBookDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.appBarLayout)

        binding.toolbar.setNavigationOnClickListener { finish() }

        val book = Book(
            id = intent.getStringExtra(EXTRA_BOOK_ID).orEmpty(),
            title = intent.getStringExtra(EXTRA_BOOK_TITLE) ?: getString(R.string.placeholder_book_title),
            author = intent.getStringExtra(EXTRA_BOOK_AUTHOR) ?: getString(R.string.placeholder_author),
            price = intent.getDoubleExtra(EXTRA_BOOK_PRICE, 0.0),
            coverUrl = intent.getStringExtra(EXTRA_BOOK_COVER).orEmpty(),
            description = intent.getStringExtra(EXTRA_BOOK_DESC) ?: getString(R.string.placeholder_description),
            category = intent.getStringExtra(EXTRA_BOOK_CATEGORY) ?: getString(R.string.cat_all),
            pages = intent.getIntExtra(EXTRA_BOOK_PAGES, 0),
            language = intent.getStringExtra(EXTRA_BOOK_LANG) ?: "FR",
            rating = intent.getFloatExtra(EXTRA_BOOK_RATING, 4.5f),
            stockQuantity = intent.getIntExtra(EXTRA_BOOK_STOCK_QUANTITY, 0),
            inStock = intent.getIntExtra(EXTRA_BOOK_STOCK_QUANTITY, 0) > 0
        )

        bindBook(book)
        setupActions(book)
    }

    private fun bindBook(book: Book) {
        if (book.stockQuantity <= 0) {
            binding.btnAddToCart.visibility = View.GONE
        } else {
            binding.btnAddToCart.visibility = View.VISIBLE
            binding.btnAddToCart.setStockAvailability(book.stockQuantity)
        }
        binding.btnBuyNow.setStockAvailability(book.stockQuantity, R.string.lbl_buy_now)
        binding.toolbar.title = book.title
        binding.tvTitle.text = book.title
        binding.tvAuthor.text = book.author
        binding.tvPrice.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(book.price)
        )
        binding.ratingBar.rating = book.rating
        binding.tvRating.text = String.format("%.1f", book.rating)
        binding.chipPages.text = if (book.pages > 0) "${book.pages} ${getString(R.string.lbl_pages)}" else getString(R.string.lbl_pages)
        binding.chipLanguage.text = book.language
        binding.chipCategory.text = book.category
        binding.tvDescription.text = book.description

        if (book.coverUrl.isNotBlank()) {
            Glide.with(this)
                .load(book.coverUrl)
                .placeholder(R.drawable.ic_book_logo)
                .error(R.drawable.ic_book_logo)
                .centerCrop()
                .into(binding.ivBookCover)
        } else {
            binding.ivBookCover.setImageResource(R.drawable.ic_book_logo)
        }
    }

    private fun setupActions(book: Book) {
        binding.tvReadMore.setOnClickListener {
            isExpanded = !isExpanded
            binding.tvDescription.maxLines = if (isExpanded) Int.MAX_VALUE else 4
        }

        val uid = SessionManager(this).getCurrentUser().id
        if (uid.isNotBlank() && book.id.isNotBlank()) {
            lifecycleScope.launch {
                val isFav = BookAppRepository.isFavorite(this@BookDetailActivity, uid, book.id)
                binding.btnFavorite.alpha = if (isFav) 1.0f else 0.45f
            }
        }

        binding.btnFavorite.setOnClickListener {
            if (uid.isBlank() || book.id.isBlank()) return@setOnClickListener
            lifecycleScope.launch {
                val isNowFav = BookAppRepository.toggleFavorite(this@BookDetailActivity, uid, book)
                binding.btnFavorite.alpha = if (isNowFav) 1.0f else 0.45f
                AppFeedback.showInfo(
                    binding.root,
                    getString(
                        if (isNowFav) R.string.msg_added_to_favorites
                        else R.string.msg_removed_from_favorites
                    )
                )
            }
        }

        binding.fabShare.setOnClickListener {
            val shareText = "${book.title} — ${book.author}\n" +
                "${CartNotificationHelper.formatTnd(book.price)} TND\n\n${book.description}"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, book.title)
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.cd_share_book)))
        }

        binding.btnAddToCart.setOnClickListener {
            val uid = SessionManager(this).getCurrentUser().id
            if (uid.isBlank() || book.id.isBlank()) return@setOnClickListener

            lifecycleScope.launch {
                val result = BookAppRepository.addToCart(this@BookDetailActivity, uid, book)
                if (result.isFailure) {
                    val error = result.exceptionOrNull()
                    Snackbar.make(
                        binding.root,
                        if (error?.message == "INSUFFICIENT_STOCK") {
                            getString(R.string.err_insufficient_stock)
                        } else {
                            error?.localizedMessage ?: getString(R.string.admin_action_failed)
                        },
                        Snackbar.LENGTH_LONG
                    ).show()
                    return@launch
                }
                CartNotificationHelper.notifyAddedToCart(this@BookDetailActivity, book)
                Snackbar.make(
                    binding.root,
                    getString(R.string.msg_added_to_cart, book.title),
                    Snackbar.LENGTH_SHORT
                ).setAction(getString(R.string.btn_view_cart)) {
                    startActivity(
                        Intent(this@BookDetailActivity, MainActivity::class.java).apply {
                            putExtra(MainActivity.EXTRA_SELECTED_TAB, R.id.nav_cart)
                            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                    )
                    finish()
                }.show()
            }
        }

        binding.btnBuyNow.setOnClickListener {
            val uid = SessionManager(this).getCurrentUser().id
            if (uid.isBlank() || book.id.isBlank()) return@setOnClickListener

            lifecycleScope.launch {
                val result = BookAppRepository.addToCart(this@BookDetailActivity, uid, book)
                if (result.isFailure) {
                    val error = result.exceptionOrNull()
                    Snackbar.make(
                        binding.root,
                        if (error?.message == "INSUFFICIENT_STOCK") {
                            getString(R.string.err_insufficient_stock)
                        } else {
                            error?.localizedMessage ?: getString(R.string.admin_action_failed)
                        },
                        Snackbar.LENGTH_LONG
                    ).show()
                    return@launch
                }
                CartNotificationHelper.notifyAddedToCart(this@BookDetailActivity, book)
                startActivity(
                    Intent(this@BookDetailActivity, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_SELECTED_TAB, R.id.nav_cart)
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                )
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_BOOK_ID = "extra_book_id"
        const val EXTRA_BOOK_TITLE = "extra_book_title"
        const val EXTRA_BOOK_AUTHOR = "extra_book_author"
        const val EXTRA_BOOK_PRICE = "extra_book_price"
        const val EXTRA_BOOK_COVER = "extra_book_cover"
        const val EXTRA_BOOK_DESC = "extra_book_desc"
        const val EXTRA_BOOK_CATEGORY = "extra_book_category"
        const val EXTRA_BOOK_PAGES = "extra_book_pages"
        const val EXTRA_BOOK_LANG = "extra_book_lang"
        const val EXTRA_BOOK_RATING = "extra_book_rating"
        const val EXTRA_BOOK_STOCK_QUANTITY = "extra_book_stock_quantity"
    }
}
