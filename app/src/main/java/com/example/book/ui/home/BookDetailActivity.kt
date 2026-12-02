package com.example.book.ui.home

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.book.R
import com.example.book.data.FirebaseRepository
import com.example.book.databinding.ActivityBookDetailBinding
import com.example.book.model.Book
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.SessionManager
import kotlinx.coroutines.launch

class BookDetailActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityBookDetailBinding
    private var isExpanded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBookDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbar)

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
            rating = intent.getFloatExtra(EXTRA_BOOK_RATING, 4.5f)
        )

        bindBook(book)
        setupActions(book)
    }

    private fun bindBook(book: Book) {
        binding.collapsingToolbar.title = book.title
        binding.tvTitle.text = book.title
        binding.tvAuthor.text = book.author
        binding.tvPrice.text = getString(R.string.lbl_currency_format, String.format("%.0f", book.price))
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

        binding.btnAddToCart.setOnClickListener {
            val uid = FirebaseRepository.currentUserId()
                ?: SessionManager(this).getCurrentUser().id
            if (uid.isBlank() || book.id.isBlank()) return@setOnClickListener

            lifecycleScope.launch {
                FirebaseRepository.addToCart(uid, book)
                    .onSuccess { AppFeedback.showSuccess(binding.root, "${book.title} added to cart") }
                    .onFailure { AppFeedback.showError(binding.root, it.localizedMessage ?: "Failed") }
            }
        }

        binding.btnBuyNow.setOnClickListener {
            val uid = FirebaseRepository.currentUserId()
                ?: SessionManager(this).getCurrentUser().id
            if (uid.isBlank() || book.id.isBlank()) return@setOnClickListener

            lifecycleScope.launch {
                FirebaseRepository.addToCart(uid, book)
                    .onSuccess {
                        AppFeedback.showInfo(binding.root, "${book.title} added to cart")
                    }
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
    }
}
